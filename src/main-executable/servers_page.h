#ifndef SERVERS_PAGE_H
#define SERVERS_PAGE_H

#include <adwaita.h>

/* "N contacted, M blocked" for App info's Servers row (docs/domain-filter.md) */
char *servers_summary(const char *id);
/* the Servers page of the app's Flatpak id over parent; summary_row (may be NULL) gets the new
 * summary, changed (may be NULL) is called after the rules changed, restart (may be NULL) restarts the
 * app if it runs, after "Allow All and Restart" */
void servers_page_show(GtkWidget *parent, const char *id, const char *package, GtkWidget *summary_row, void (*changed)(gpointer data),
                       void (*restart)(gpointer data), gpointer data);
/* the "Servers" group of the Android apps page: filter on/off, tracker list and rules for all apps */
GtkWidget *servers_all_apps_group(void);
void servers_all_apps_set_toasts(GtkWidget *group, AdwToastOverlay *toasts);

#endif
