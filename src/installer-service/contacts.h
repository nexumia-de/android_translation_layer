#pragma once

#include <gio/gio.h>

/* Contact Scopes, see contacts.c: the permission store id of an app's picked contacts */
#define CONTACT_SCOPES "atl.contact-scopes"

char **contacts_scope(GDBusConnection *bus, const char *app_id);
/* answer the invocation from a thread and call release when done */
void contacts_handle_scoped(GDBusMethodInvocation *invocation, const char *app_id, void (*release)(void));
void contacts_handle_address_book(GDBusMethodInvocation *invocation, void (*release)(void));
