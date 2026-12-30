#include <gtk/gtk.h>
#include <jni.h>

#include "../defines.h"
#include "../util.h"
#include "../generated_headers/android_app_AlertDialog.h"
#include "dialog.h"

struct _ListEntry {
	GObject parent;
	const char *text;
};
G_DECLARE_FINAL_TYPE(ListEntry, list_entry, ATL, LIST_ENTRY, GObject);
static void list_entry_class_init(ListEntryClass *cls) {}
static void list_entry_init(ListEntry *self) {}
G_DEFINE_TYPE(ListEntry, list_entry, G_TYPE_OBJECT)

static void setup_listitem_cb(GtkListItemFactory *factory, GtkListItem *list_item)
{
	GtkWidget *label = gtk_label_new("");
	gtk_label_set_xalign(GTK_LABEL(label), 0);
	gtk_label_set_wrap(GTK_LABEL(label), TRUE);
	gtk_list_item_set_child(list_item, label);
}

static void bind_listitem_cb(GtkListItemFactory *factory, GtkListItem *list_item)
{
	GtkWidget *label = gtk_list_item_get_child(list_item);
	ListEntry *entry = gtk_list_item_get_item(list_item);

	atl_safe_gtk_label_set_text(GTK_LABEL(label), entry->text);
}

static void activate_cb(GtkListView *list, guint position, gpointer user_data)
{
	JNIEnv *env = get_jni_env();

	jobject this = g_object_get_data(G_OBJECT(list), "this");
	jobject on_click = g_object_get_data(G_OBJECT(list), "on_click");
	J__DialogInterface__OnClickListener__onClick(env, on_click, this, position);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

JNIEXPORT void JNICALL Java_android_app_AlertDialog_nativeConstruct(JNIEnv *env, jobject this, jlong ptr, jlong button_positive_ptr, jlong button_negative_ptr, jlong button_neutral_ptr)
{
	GtkWidget *dialog = GTK_WIDGET(_PTR(ptr));
	GtkBox *content_area = GTK_BOX(gtk_box_new(GTK_ORIENTATION_VERTICAL, 6));
	/* the layer has no background of its own, unlike the window a dialog used to be */
	gtk_widget_add_css_class(GTK_WIDGET(content_area), "background");
	gtk_widget_add_css_class(GTK_WIDGET(content_area), "ATL-dialog-card");

	GtkLabel *title = GTK_LABEL(gtk_label_new(NULL));
	gtk_widget_add_css_class(GTK_WIDGET(title), "title-4");
	gtk_label_set_wrap(title, TRUE);
	gtk_label_set_xalign(title, 0);
	gtk_widget_set_visible(GTK_WIDGET(title), FALSE);
	gtk_box_append(content_area, GTK_WIDGET(title));
	atl_dialog_set_title_label(dialog, title);

	GtkLabel *label = GTK_LABEL(gtk_label_new(NULL));
	gtk_label_set_wrap(label, TRUE);
	gtk_label_set_max_width_chars(label, 50);
	gtk_label_set_xalign(label, 0);
	gtk_box_append(content_area, GTK_WIDGET(label));
	g_object_set_data_full(G_OBJECT(dialog), "label", g_object_ref(label), g_object_unref);

	GtkListItemFactory *factory = gtk_signal_list_item_factory_new();
	g_signal_connect(factory, "setup", G_CALLBACK(setup_listitem_cb), NULL);
	g_signal_connect(factory, "bind", G_CALLBACK(bind_listitem_cb), NULL);
	GtkListView *list = GTK_LIST_VIEW(gtk_list_view_new(NULL, factory));
	gtk_list_view_set_single_click_activate(list, TRUE);
	gtk_widget_add_css_class(GTK_WIDGET(list), "ATL-dialog-list");
	g_signal_connect(list, "activate", G_CALLBACK(activate_cb), NULL);
	gtk_box_append(content_area, GTK_WIDGET(list));
	g_object_set_data_full(G_OBJECT(dialog), "list", g_object_ref(list), g_object_unref);

	/* one row in Android's order, the button that goes ahead on the right */
	GtkBox *buttons = GTK_BOX(gtk_box_new(GTK_ORIENTATION_HORIZONTAL, 6));
	gtk_box_set_homogeneous(buttons, TRUE);
	gtk_widget_add_css_class(GTK_WIDGET(buttons), "ATL-dialog-buttons");
	gtk_box_append(buttons, gtk_widget_get_parent(GTK_WIDGET(_PTR(button_neutral_ptr))));
	gtk_box_append(buttons, gtk_widget_get_parent(GTK_WIDGET(_PTR(button_negative_ptr))));
	gtk_box_append(buttons, gtk_widget_get_parent(GTK_WIDGET(_PTR(button_positive_ptr))));
	gtk_box_append(content_area, GTK_WIDGET(buttons));

	atl_dialog_set_child(dialog, GTK_WIDGET(content_area));
}

JNIEXPORT void JNICALL Java_android_app_AlertDialog_nativeSetMessage(JNIEnv *env, jobject this, jlong ptr, jstring message)
{
	GtkWidget *dialog = GTK_WIDGET(_PTR(ptr));
	GtkLabel *label = g_object_get_data(G_OBJECT(dialog), "label");
	const char *nativeMessage = message ? (*env)->GetStringUTFChars(env, message, NULL) : NULL;
	gtk_label_set_text(label, nativeMessage);
	if (message)
		(*env)->ReleaseStringUTFChars(env, message, nativeMessage);
}

JNIEXPORT void JNICALL Java_android_app_AlertDialog_nativeSetItems(JNIEnv *env, jobject this, jlong ptr, jobjectArray items, jobject on_click)
{
	GtkWidget *dialog = GTK_WIDGET(_PTR(ptr));
	GtkListView *list = g_object_get_data(G_OBJECT(dialog), "list");

	GListStore *store = g_list_store_new(list_entry_get_type());
	int stringCount = (*env)->GetArrayLength(env, items);
	for (int i = 0; i < stringCount; i++) {
		ListEntry *entry = ATL_LIST_ENTRY(g_object_new(list_entry_get_type(), NULL));
		entry->text = _CSTRING((*env)->GetObjectArrayElement(env, items, i));
		g_list_store_append(store, entry);
	}
	/* a tap chooses an item, none is marked before */
	GtkSelectionModel *model = GTK_SELECTION_MODEL(gtk_no_selection_new(G_LIST_MODEL(store)));
	gtk_list_view_set_model(list, model);

	g_object_set_data(G_OBJECT(list), "this", _REF(this));
	g_object_set_data(G_OBJECT(list), "on_click", _REF(on_click));
}

JNIEXPORT void JNICALL Java_android_app_AlertDialog_nativeSetView(JNIEnv *env, jobject this, jlong ptr, jlong widget_ptr)
{
	GtkWindow *dialog = GTK_WINDOW(_PTR(ptr));
	GtkWidget *widget = gtk_widget_get_parent(GTK_WIDGET(_PTR(widget_ptr)));
	GtkWidget *content_area = gtk_window_get_child(dialog);
	GtkWidget *label = g_object_get_data(G_OBJECT(dialog), "label");

	gtk_widget_insert_after(widget, content_area, label);
}
