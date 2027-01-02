/* The Camera portal, as far as ATL uses it, on the session bus of a test: nobody is asked, the
 * answer is the first argument. The PipeWire connection is the test's own PipeWire, and like
 * xdg-desktop-portal it is refused without the grant. */
#include <gio/gio.h>
#include <gio/gunixfdlist.h>
#include <gio/gunixsocketaddress.h>
#include <string.h>

static gboolean allow;
static gboolean granted;

static const char INTERFACE[] =
	"<node><interface name='org.freedesktop.portal.Camera'>"
	"<method name='AccessCamera'><arg type='a{sv}' direction='in'/><arg type='o' direction='out'/></method>"
	"<method name='OpenPipeWireRemote'><arg type='a{sv}' direction='in'/><arg type='h' direction='out'/></method>"
	"<property name='IsCameraPresent' type='b' access='read'/>"
	"<property name='version' type='u' access='read'/>"
	"</interface></node>";

static void access_camera(GDBusConnection *bus, const char *sender, GVariant *parameters, GDBusMethodInvocation *invocation)
{
	GVariant *options = g_variant_get_child_value(parameters, 0);
	const char *token = "t";
	g_variant_lookup(options, "handle_token", "&s", &token);
	char *name = g_strdup(sender + 1);
	g_strdelimit(name, ".", '_');
	char *path = g_strdup_printf("/org/freedesktop/portal/desktop/request/%s/%s", name, token);
	g_dbus_method_invocation_return_value(invocation, g_variant_new("(o)", path));
	granted = allow;
	g_dbus_connection_emit_signal(bus, sender, path, "org.freedesktop.portal.Request", "Response",
	                              g_variant_new("(ua{sv})", allow ? 0 : 1, NULL), NULL);
	g_free(path);
	g_free(name);
	g_variant_unref(options);
}

static void open_remote(GDBusMethodInvocation *invocation)
{
	GError *error = NULL;
	if (!granted) {
		g_dbus_method_invocation_return_dbus_error(invocation, "org.freedesktop.portal.Error.NotAllowed", "Permission denied");
		return;
	}
	char *path = g_build_filename(g_getenv("XDG_RUNTIME_DIR"), "pipewire-0", NULL);
	GSocketAddress *address = g_unix_socket_address_new(path);
	GSocket *socket = g_socket_new(G_SOCKET_FAMILY_UNIX, G_SOCKET_TYPE_STREAM, G_SOCKET_PROTOCOL_DEFAULT, &error);
	if (socket && g_socket_connect(socket, address, NULL, &error)) {
		GUnixFDList *fds = g_unix_fd_list_new();
		int index = g_unix_fd_list_append(fds, g_socket_get_fd(socket), &error);
		g_dbus_method_invocation_return_value_with_unix_fd_list(invocation, g_variant_new("(h)", index), fds);
		g_object_unref(fds);
	} else {
		g_dbus_method_invocation_return_gerror(invocation, error);
	}
	g_clear_error(&error);
	g_clear_object(&socket);
	g_object_unref(address);
	g_free(path);
}

static void call(GDBusConnection *bus, const char *sender, const char *object, const char *interface, const char *method,
                 GVariant *parameters, GDBusMethodInvocation *invocation, gpointer data)
{
	g_printerr("mock portal: %s\n", method);
	if (!strcmp(method, "AccessCamera"))
		access_camera(bus, sender, parameters, invocation);
	else
		open_remote(invocation);
}

static GVariant *property(GDBusConnection *bus, const char *sender, const char *object, const char *interface,
                          const char *name, GError **error, gpointer data)
{
	return strcmp(name, "version") ? g_variant_new_boolean(TRUE) : g_variant_new_uint32(1);
}

static void bus_acquired(GDBusConnection *bus, const char *name, gpointer data)
{
	static const GDBusInterfaceVTable vtable = {call, property, NULL};
	GDBusNodeInfo *node = g_dbus_node_info_new_for_xml(INTERFACE, NULL);
	g_dbus_connection_register_object(bus, "/org/freedesktop/portal/desktop", node->interfaces[0], &vtable, NULL, NULL, NULL);
}

int main(int argc, char **argv)
{
	allow = argc > 1 && !strcmp(argv[1], "allow");
	g_bus_own_name(G_BUS_TYPE_SESSION, "org.freedesktop.portal.Desktop", G_BUS_NAME_OWNER_FLAGS_NONE,
	               bus_acquired, NULL, NULL, NULL, NULL);
	g_main_loop_run(g_main_loop_new(NULL, FALSE));
	return 0;
}
