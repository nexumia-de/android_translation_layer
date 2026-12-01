/* Contact Scopes (docs/hardening-roadmap.md, phase 4; GrapheneOS' model): an app with READ_CONTACTS
 * sees only the contacts the user picked for it in App info, never the whole address book. The
 * picks are scope keys ("<address book uid>\t<contact uid>") in the permission store, table
 * de.nexumia.atl, id atl.contact-scopes, app = the Flatpak app id. This file reads them from
 * evolution-data-server (the address books GNOME Contacts shows: local and CardDAV) on the host,
 * outside every sandbox, and hands the app only those contacts: names, phones and emails, without
 * the address book they come from and without photos. EDS is optional at build time; without it
 * apps see no contacts. */

#include <gio/gio.h>
#include <string.h>

#include "contacts.h"

#ifdef HAVE_EBOOK
#include <libebook/libebook.h>
#endif

#define STORE_NAME  "org.freedesktop.impl.portal.PermissionStore"
#define STORE_PATH  "/org/freedesktop/impl/portal/PermissionStore"
#define STORE_TABLE "de.nexumia.atl"

/* the app's picks, NULL-terminated; never NULL */
char **contacts_scope(GDBusConnection *bus, const char *app_id)
{
	GVariant *reply = g_dbus_connection_call_sync(bus, STORE_NAME, STORE_PATH, STORE_NAME, "GetPermission",
	                                              g_variant_new("(sss)", STORE_TABLE, CONTACT_SCOPES, app_id),
	                                              G_VARIANT_TYPE("(as)"), G_DBUS_CALL_FLAGS_NONE, -1, NULL, NULL);
	if (!reply)
		return g_new0(char *, 1);
	char **keys;
	g_variant_get(reply, "(^as)", &keys);
	g_variant_unref(reply);
	return keys;
}

/* stable for one app and contact, different for every app, so apps cannot match their ids; positive
 * and below 2^40, so Android's data row ids (contact id * 256 + n) still fit */
static gint64 contact_id(const char *app_id, const char *key)
{
	char *input = g_strconcat(app_id, "\n", key, NULL);
	GChecksum *sum = g_checksum_new(G_CHECKSUM_SHA256);
	g_checksum_update(sum, (const guchar *)input, -1);
	guint8 digest[32];
	gsize len = sizeof(digest);
	g_checksum_get_digest(sum, digest, &len);
	g_checksum_free(sum);
	g_free(input);
	gint64 id = 0;
	for (int i = 0; i < 5; i++)
		id = (id << 8) | digest[i];
	return id ? id : 1;
}

#ifdef HAVE_EBOOK

/* Android's ContactsContract.CommonDataKinds.Phone.TYPE_* for a vCard TEL's TYPE parameters */
static guint32 phone_type(EVCardAttribute *attr)
{
	gboolean fax = e_vcard_attribute_has_type(attr, "FAX");
	if (e_vcard_attribute_has_type(attr, "CELL"))
		return 2; // MOBILE
	if (e_vcard_attribute_has_type(attr, "PAGER"))
		return 6;
	if (e_vcard_attribute_has_type(attr, "HOME"))
		return fax ? 5 : 1; // FAX_HOME, HOME
	if (e_vcard_attribute_has_type(attr, "WORK"))
		return fax ? 4 : 3; // FAX_WORK, WORK
	if (fax)
		return 13; // OTHER_FAX
	if (e_vcard_attribute_has_type(attr, "CAR"))
		return 9;
	if (e_vcard_attribute_has_type(attr, "X-EVOLUTION-COMPANY"))
		return 10; // COMPANY_MAIN
	if (e_vcard_attribute_has_type(attr, "PREF") || e_vcard_attribute_has_type(attr, "VOICE"))
		return 12; // MAIN
	return 7; // OTHER
}

/* Email.TYPE_*: HOME 1, WORK 2, OTHER 3 */
static guint32 email_type(EVCardAttribute *attr)
{
	if (e_vcard_attribute_has_type(attr, "HOME"))
		return 1;
	if (e_vcard_attribute_has_type(attr, "WORK"))
		return 2;
	return 3;
}

static void add_values(GVariantBuilder *builder, EContact *contact, const char *name, guint32 (*type)(EVCardAttribute *))
{
	g_variant_builder_open(builder, G_VARIANT_TYPE("a(uss)"));
	for (GList *l = e_vcard_get_attributes(E_VCARD(contact)); l; l = l->next) {
		EVCardAttribute *attr = l->data;
		if (g_ascii_strcasecmp(e_vcard_attribute_get_name(attr), name))
			continue;
		char *value = e_vcard_attribute_get_value(attr);
		if (value && *g_strstrip(value))
			g_variant_builder_add(builder, "(uss)", type(attr), value, "");
		g_free(value);
	}
	g_variant_builder_close(builder);
}

static const char *first_value(EContact *contact, const char *name)
{
	for (GList *l = e_vcard_get_attributes(E_VCARD(contact)); l; l = l->next) {
		EVCardAttribute *attr = l->data;
		if (!g_ascii_strcasecmp(e_vcard_attribute_get_name(attr), name)) {
			GList *values = e_vcard_attribute_get_values(attr);
			if (values && values->data && *(const char *)values->data)
				return values->data;
		}
	}
	return NULL;
}

/* what the address book and Android call the contact */
static char *display_name(EContact *contact)
{
	const char *full = e_contact_get_const(contact, E_CONTACT_FULL_NAME);
	if (full && *full)
		return g_strdup(full);
	const char *org = e_contact_get_const(contact, E_CONTACT_ORG);
	if (org && *org)
		return g_strdup(org);
	const char *other = first_value(contact, EVC_TEL);
	if (!other)
		other = first_value(contact, EVC_EMAIL);
	return g_strdup(other ? other : "");
}

/* address book uid -> EBookClient, for this call */
static EBookClient *book(GHashTable *clients, ESourceRegistry *registry, const char *source_uid)
{
	if (g_hash_table_contains(clients, source_uid))
		return g_hash_table_lookup(clients, source_uid);
	EBookClient *client = NULL;
	ESource *source = e_source_registry_ref_source(registry, source_uid);
	if (source && e_source_registry_check_enabled(registry, source)) {
		GError *err = NULL;
		/* 0: do not wait for the network, a CardDAV book answers from its local copy */
		client = (EBookClient *)e_book_client_connect_sync(source, 0, NULL, &err);
		if (!client) {
			g_warning("contacts: opening address book: %s", err->message);
			g_error_free(err);
		}
	}
	g_clear_object(&source);
	g_hash_table_insert(clients, g_strdup(source_uid), client);
	return client;
}

static void unref_if_set(gpointer object)
{
	if (object)
		g_object_unref(object);
}

static void scoped_thread(GTask *task, gpointer source_object, gpointer task_data, GCancellable *cancellable)
{
	GDBusMethodInvocation *invocation = source_object;
	const char *app_id = task_data;
	GVariantBuilder builder;
	g_variant_builder_init(&builder, G_VARIANT_TYPE("a(xsssa(uss)a(uss))"));
	char **keys = contacts_scope(g_dbus_method_invocation_get_connection(invocation), app_id);
	ESourceRegistry *registry = keys[0] ? e_source_registry_new_sync(NULL, NULL) : NULL;
	GHashTable *clients = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, unref_if_set);
	for (int i = 0; registry && keys[i]; i++) {
		char **parts = g_strsplit(keys[i], "\t", 2);
		EBookClient *client = parts[0] && parts[1] ? book(clients, registry, parts[0]) : NULL;
		EContact *contact = NULL;
		/* a contact deleted since it was picked is just left out */
		if (client && e_book_client_get_contact_sync(client, parts[1], &contact, NULL, NULL) && contact) {
			char *name = display_name(contact);
			EContactName *n = e_contact_get(contact, E_CONTACT_NAME);
			g_variant_builder_open(&builder, G_VARIANT_TYPE("(xsssa(uss)a(uss))"));
			g_variant_builder_add(&builder, "x", contact_id(app_id, keys[i]));
			g_variant_builder_add(&builder, "s", name);
			g_variant_builder_add(&builder, "s", n && n->given ? n->given : "");
			g_variant_builder_add(&builder, "s", n && n->family ? n->family : "");
			add_values(&builder, contact, EVC_TEL, phone_type);
			add_values(&builder, contact, EVC_EMAIL, email_type);
			g_variant_builder_close(&builder);
			if (n)
				e_contact_name_free(n);
			g_free(name);
			g_object_unref(contact);
		}
		g_strfreev(parts);
	}
	g_hash_table_unref(clients);
	g_clear_object(&registry);
	g_strfreev(keys);
	g_dbus_method_invocation_return_value(invocation, g_variant_new("(a(xsssa(uss)a(uss)))", &builder));
	g_task_return_boolean(task, TRUE);
}

static int compare_entries(gconstpointer a, gconstpointer b)
{
	GVariant *const *va = a, *const *vb = b;
	const char *na, *nb;
	g_variant_get(*va, "(&s&s&s)", NULL, &na, NULL);
	g_variant_get(*vb, "(&s&s&s)", NULL, &nb, NULL);
	char *ka = g_utf8_collate_key(na, -1), *kb = g_utf8_collate_key(nb, -1);
	int r = strcmp(ka, kb);
	g_free(ka);
	g_free(kb);
	return r;
}

static void address_book_thread(GTask *task, gpointer source_object, gpointer task_data, GCancellable *cancellable)
{
	GDBusMethodInvocation *invocation = source_object;
	GError *err = NULL;
	ESourceRegistry *registry = e_source_registry_new_sync(NULL, &err);
	if (!registry) {
		g_dbus_method_invocation_return_gerror(invocation, err);
		g_error_free(err);
		g_task_return_boolean(task, TRUE);
		return;
	}
	GPtrArray *entries = g_ptr_array_new_with_free_func((GDestroyNotify)g_variant_unref);
	EBookQuery *query = e_book_query_any_field_contains("");
	char *sexp = e_book_query_to_string(query);
	e_book_query_unref(query);
	GList *sources = e_source_registry_list_enabled(registry, E_SOURCE_EXTENSION_ADDRESS_BOOK);
	for (GList *l = sources; l; l = l->next) {
		ESource *source = l->data;
		EBookClient *client = (EBookClient *)e_book_client_connect_sync(source, 0, NULL, NULL);
		GSList *contacts = NULL;
		if (client && e_book_client_get_contacts_sync(client, sexp, &contacts, NULL, NULL)) {
			for (GSList *c = contacts; c; c = c->next) {
				EContact *contact = c->data;
				if (e_contact_get(contact, E_CONTACT_IS_LIST))
					continue;
				const char *uid = e_contact_get_const(contact, E_CONTACT_UID);
				if (!uid)
					continue;
				char *key = g_strconcat(e_source_get_uid(source), "\t", uid, NULL);
				char *name = display_name(contact);
				const char *detail = first_value(contact, EVC_TEL);
				if (!detail)
					detail = first_value(contact, EVC_EMAIL);
				g_ptr_array_add(entries, g_variant_ref_sink(g_variant_new("(sss)", key, name, detail ? detail : "")));
				g_free(name);
				g_free(key);
			}
			g_slist_free_full(contacts, g_object_unref);
		}
		g_clear_object(&client);
	}
	g_list_free_full(sources, g_object_unref);
	g_free(sexp);
	g_object_unref(registry);
	g_ptr_array_sort(entries, compare_entries);
	GVariantBuilder builder;
	g_variant_builder_init(&builder, G_VARIANT_TYPE("a(sss)"));
	for (guint i = 0; i < entries->len; i++)
		g_variant_builder_add_value(&builder, g_ptr_array_index(entries, i));
	g_ptr_array_unref(entries);
	g_dbus_method_invocation_return_value(invocation, g_variant_new("(a(sss))", &builder));
	g_task_return_boolean(task, TRUE);
}

#else

static void scoped_thread(GTask *task, gpointer source_object, gpointer task_data, GCancellable *cancellable)
{
	g_dbus_method_invocation_return_value(source_object, g_variant_new("(a(xsssa(uss)a(uss)))", NULL));
	g_task_return_boolean(task, TRUE);
	(void)contact_id;
}

static void address_book_thread(GTask *task, gpointer source_object, gpointer task_data, GCancellable *cancellable)
{
	g_dbus_method_invocation_return_dbus_error(source_object, "org.freedesktop.DBus.Error.NotSupported",
	                                           "built without evolution-data-server");
	g_task_return_boolean(task, TRUE);
}

#endif

static void done(GObject *source, GAsyncResult *res, gpointer user_data)
{
	void (*release)(void) = user_data;
	release();
}

/* EDS calls block (opening a book can take a while), so both run in a thread; the invocation is
 * answered there. release is called when it is done. */
void contacts_handle_scoped(GDBusMethodInvocation *invocation, const char *app_id, void (*release)(void))
{
	GTask *task = g_task_new(invocation, NULL, done, release);
	g_task_set_task_data(task, g_strdup(app_id), g_free);
	g_task_run_in_thread(task, scoped_thread);
	g_object_unref(task);
}

void contacts_handle_address_book(GDBusMethodInvocation *invocation, void (*release)(void))
{
	GTask *task = g_task_new(invocation, NULL, done, release);
	g_task_run_in_thread(task, address_book_thread);
	g_object_unref(task);
}
