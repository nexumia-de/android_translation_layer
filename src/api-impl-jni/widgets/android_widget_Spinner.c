#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "AdapterView.h"
#include "WrapperWidget.h"
#include "atl_rotate_box.h"

#include "../generated_headers/android_view_View.h"
#include "../generated_headers/android_widget_Spinner.h"

static void range_list_model_init(RangeListModel *list_model) {}
static void range_list_model_class_init(RangeListModelClass *class) {}

static guint range_list_model_get_n_items(GListModel *list_model)
{
	return (RANGE_LIST_MODEL(list_model))->n_items;
}

static gpointer range_list_model_get_item(GListModel *list_model, guint index)
{
	if (index >= RANGE_LIST_MODEL(list_model)->n_items)
		return NULL;
	RangeListItem *item = g_object_new(range_list_item_get_type(), NULL);
	item->model = RANGE_LIST_MODEL(list_model);
	return item;
}

static void range_list_model_model_init(GListModelInterface *iface)
{
	iface->get_n_items = range_list_model_get_n_items;
	iface->get_item_type = (GType (*)(GListModel *))range_list_item_get_type;
	iface->get_item = range_list_model_get_item;
}

G_DEFINE_TYPE_WITH_CODE(RangeListModel, range_list_model, G_TYPE_OBJECT,
                        G_IMPLEMENT_INTERFACE(G_TYPE_LIST_MODEL, range_list_model_model_init))

static void range_list_item_class_init(RangeListItemClass *cls) {}
static void range_list_item_init(RangeListItem *self) {}
G_DEFINE_TYPE(RangeListItem, range_list_item, G_TYPE_OBJECT)

/* the closed spinner and its popup differ on Android too: getView, and getDropDownView on the popup's background */
static void bind_item(GtkListItem *list_item, jobject this, gboolean drop_down)
{
	JNIEnv *env = get_jni_env();

	guint index = gtk_list_item_get_position(list_item);
	GtkWidget *old_child = gtk_list_item_get_child(list_item);
	/* the popup is a surface of its own, outside the window's scaled box: each of its
	 * items gets a box that shows the view, which is laid out in app pixels, at GTK's size */
	if (old_child && ATL_IS_ROTATE_BOX(old_child))
		old_child = gtk_widget_get_first_child(old_child);
	WrapperWidget *wrapper = WRAPPER_WIDGET(old_child);
	RangeListModel *model = RANGE_LIST_ITEM(gtk_list_item_get_item(list_item))->model;
	int n_items = g_list_model_get_n_items(G_LIST_MODEL(model));
	if (index >= n_items) {
		printf("invalid index: %d >= %d\n", index, n_items);
		exit(0);
	}
	jobject convert_view = wrapper ? wrapper->jobj : NULL;
	jobject view = _REF(drop_down ? J__SpinnerAdapter__getDropDownView(env, model->adapter, index, convert_view, model->jobject)
	                              : J__Adapter__getView(env, model->adapter, index, convert_view, model->jobject));
	GtkWidget *child = gtk_widget_get_parent(GTK_WIDGET(_PTR(_GET_LONG_FIELD(view, "widget"))));
	if (drop_down) {
		jobject background_drawable = _GET_OBJ_FIELD(this, "popupBackground", "Landroid/graphics/drawable/Drawable;");
		GdkPaintable *background_paintable = background_drawable ? GDK_PAINTABLE(_PTR(_GET_LONG_FIELD(background_drawable, "paintable"))) : NULL;
		wrapper_widget_set_background(WRAPPER_WIDGET(child), background_paintable);
		if (child == old_child)
			return;
		GtkWidget *parent = gtk_widget_get_parent(child);
		if (parent && ATL_IS_ROTATE_BOX(parent)) {
			child = parent;
		} else {
			if (parent)
				gtk_widget_unparent(child);
			child = atl_rotate_box_new(child);
		}
	}
	gtk_list_item_set_child(list_item, child);
}

static void bind_button_item_cb(GtkListItemFactory *factory, GtkListItem *list_item, jobject this)
{
	bind_item(list_item, this, FALSE);
}

static void bind_popup_item_cb(GtkListItemFactory *factory, GtkListItem *list_item, jobject this)
{
	bind_item(list_item, this, TRUE);
}

static void on_selected_changed(GtkDropDown *dropdown, GParamSpec *pspec, WrapperWidget *wrapper)
{
	if (!wrapper->jobj)
		return;
	JNIEnv *env = get_jni_env();
	guint selected = gtk_drop_down_get_selected(dropdown);
	J__Spinner__onGtkSelected(env, wrapper->jobj, selected == GTK_INVALID_LIST_POSITION ? -1 : (jint)selected);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

JNIEXPORT jlong JNICALL Java_android_widget_Spinner_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	WrapperWidget *wrapper = g_object_ref(WRAPPER_WIDGET(wrapper_widget_new()));
	wrapper_widget_set_jobject(wrapper, env, this);
	GtkListItemFactory *factory = gtk_signal_list_item_factory_new();
	g_signal_connect(factory, "bind", G_CALLBACK(bind_button_item_cb), wrapper->jobj);
	GtkListItemFactory *list_factory = gtk_signal_list_item_factory_new();
	g_signal_connect(list_factory, "bind", G_CALLBACK(bind_popup_item_cb), wrapper->jobj);
	RangeListModel *model = g_object_new(range_list_model_get_type(), NULL);
	GtkWidget *dropdown = gtk_drop_down_new(G_LIST_MODEL(model), NULL);
	gtk_drop_down_set_factory(GTK_DROP_DOWN(dropdown), factory);
	gtk_drop_down_set_list_factory(GTK_DROP_DOWN(dropdown), list_factory);
	model->list_view = dropdown;
	model->jobject = _WEAK_REF(this);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), dropdown);
	gtk_widget_set_name(dropdown, "Spinner");
	// on Android, the arrow and the padding are part of the background of the view
	gtk_widget_add_css_class(dropdown, "ATL-spinner");
	g_signal_connect(dropdown, "notify::selected", G_CALLBACK(on_selected_changed), wrapper);
	return _INTPTR(dropdown);
}

JNIEXPORT void JNICALL Java_android_widget_Spinner_native_1setAdapter(JNIEnv *env, jobject this, jlong widget_ptr, jobject adapter)
{
	GtkDropDown *dropdown = GTK_DROP_DOWN(_PTR(widget_ptr));
	RangeListModel *model = RANGE_LIST_MODEL(gtk_drop_down_get_model(dropdown));

	if (model->adapter)
		_UNREF(model->adapter);
	model->adapter = adapter ? _REF(adapter) : NULL;
	guint old_n_items = model->n_items;
	model->n_items = adapter ? J__Adapter__getCount(env, adapter) : 0;
	g_list_model_items_changed(G_LIST_MODEL(model), 0, old_n_items, model->n_items);
}

JNIEXPORT void JNICALL Java_android_widget_Spinner_native_1setSelected(JNIEnv *env, jobject this, jlong widget_ptr, jint position)
{
	gtk_drop_down_set_selected(GTK_DROP_DOWN(_PTR(widget_ptr)), position < 0 ? GTK_INVALID_LIST_POSITION : position);
}

JNIEXPORT void JNICALL Java_android_widget_Spinner_native_1setBackgroundDrawable(JNIEnv *env, jobject this, jlong widget_ptr, jlong paintable_ptr)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	// background must be set to the GtkToggleButton which is the first child of the GtkDropDown
	Java_android_view_View_native_1setBackgroundDrawable(env, this, _INTPTR(gtk_widget_get_first_child(widget)), paintable_ptr);
}

JNIEXPORT void JNICALL Java_android_widget_Spinner_native_1setBackgroundColor(JNIEnv *env, jobject this, jlong widget_ptr, jint color)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	// background must be set to the GtkToggleButton which is the first child of the GtkDropDown
	Java_android_view_View_native_1setBackgroundColor(env, this, _INTPTR(gtk_widget_get_first_child(widget)), color);
}
