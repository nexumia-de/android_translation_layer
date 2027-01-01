/*
 * What the launcher uses of libadwaita 1.6, for an older one (Ubuntu 24.04 has
 * 1.5): AdwButtonRow is an activatable action row there, with the same signal
 * and the title at the start instead of centred; AdwSpinner is GTK's spinner.
 */
#pragma once

#include <adwaita.h>

#if !ADW_CHECK_VERSION(1, 6, 0)
typedef AdwActionRow AdwButtonRow;
#define ADW_BUTTON_ROW(object) ADW_ACTION_ROW(object)

static inline GtkWidget *adw_button_row_new(void)
{
	return g_object_new(ADW_TYPE_ACTION_ROW, "activatable", TRUE, NULL);
}

static inline void adw_button_row_set_start_icon_name(AdwButtonRow *row, const char *icon_name)
{
	adw_action_row_add_prefix(row, gtk_image_new_from_icon_name(icon_name));
}

static inline GtkWidget *adw_spinner_new(void)
{
	return g_object_new(GTK_TYPE_SPINNER, "spinning", TRUE, NULL);
}
#endif
