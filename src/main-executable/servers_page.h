#ifndef SERVERS_PAGE_H
#define SERVERS_PAGE_H

#include <adwaita.h>

/* "N contacted" for App info's Servers row (docs/server-log.md) */
char *servers_summary(const char *id);
/* the Servers page of the app's Flatpak id over parent */
void servers_page_show(GtkWidget *parent, const char *id);
/* the "Server Log" switch of the Android apps page, for all apps */
GtkWidget *servers_log_row(void);

#endif
