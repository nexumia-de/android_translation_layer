project('android_translation_layer', ['c', 'java'], default_options: ['b_lundef=false'])

gnome = import('gnome')
fs = import('fs')

incdir_dep = declare_dependency(include_directories: '.')
add_project_dependencies(incdir_dep, language: 'c')

cc = meson.get_compiler('c')
dir_base = meson.current_source_dir()
builddir_base = meson.current_build_dir()
libart_dep = dependency('art-standalone')
libdl_bio_dep = [
	cc.find_library('dl_bio')
]
libc_bio_dep = [
	cc.find_library('c_bio')
]
bootclasspath_dir = libart_dep.get_variable(pkgconfig: 'libdir') / 'java'

art_incdir_dep = declare_dependency(include_directories: libart_dep.get_variable(pkgconfig: 'includedir'))

bootclasspath = bootclasspath_dir / 'core-all_classes.jar' + ':' + bootclasspath_dir / 'core-junit_classes.jar' + ':' + bootclasspath_dir / 'junit-runner_classes.jar'

marshal_files = gnome.genmarshal('marshal',
	sources: 'src/api-impl-jni/widgets/marshal.list',
	valist_marshallers: true,
	internal: true,
)

mpris = gnome.gdbus_codegen('mpris-dbus',
                            'src/api-impl-jni/media/org.mpris.MediaPlayer2.xml',
                            interface_prefix: 'org.mpris')
portal_openuri = gnome.gdbus_codegen('portal-openuri',
                                     'src/api-impl-jni/content/org.freedesktop.portal.OpenURI.xml',
                                     interface_prefix: 'org.freedesktop.portal')
portal_email = gnome.gdbus_codegen('portal-email',
                                   'src/api-impl-jni/content/org.freedesktop.portal.Email.xml',
                                   interface_prefix: 'org.freedesktop.portal')
unifiedpush_distributor = gnome.gdbus_codegen('unifiedpush-distributor',
                                              'src/api-impl-jni/content/org.unifiedpush.Distributor1.xml',
                                              interface_prefix: 'org.unifiedpush')
unifiedpush_connector = gnome.gdbus_codegen('unifiedpush-connector',
                                            'src/api-impl-jni/content/org.unifiedpush.Connector1.xml',
                                            interface_prefix: 'org.unifiedpush')

extra_deps = []
extra_jni_srcs = []

layer_shell_dep = dependency('gtk4-layer-shell-0', required : false)
if layer_shell_dep.found()
  extra_deps = [ layer_shell_dep ]
  extra_jni_srcs = [ 'src/api-impl-jni/app/android_atl_ATLKeyboardDialog.c' ]
  add_project_arguments('-DATL_HAS_OSK', language: 'c')
endif

# hax.jar
subdir('src/api-impl')

# api-impl.jar (with -Dstub_log=true it is built further down, from the instrumented hax.jar)
if not get_option('stub_log')
custom_target('api-impl.jar', build_by_default: true, input: [hax_jar], output: ['api-impl.jar'],
              install: true,
              install_dir : get_option('libdir') / 'java/dex/android_translation_layer',
              command: ['dx', '--dex', '--incremental', '--output='+join_paths(builddir_base, 'api-impl.jar'), hax_jar.full_path()])
endif

# gstub.jar
subdir('src/gstub')

custom_target('gstub.jar', build_by_default: true, input: [gstub_jar], output: ['gstub.jar'],
              install: true,
              install_dir : get_option('libdir') / 'java/dex/android_translation_layer',
              command: ['dx', '--dex', '--incremental', '--output='+join_paths(builddir_base, 'gstub.jar'), gstub_jar.full_path()])

# ghax.jar
subdir('src/ghax')

custom_target('ghax.jar', build_by_default: true, input: [ghax_jar], output: ['ghax.jar'],
              install: true,
              install_dir : get_option('libdir') / 'java/dex/android_translation_layer',
              command: ['dx', '--dex', '--incremental', '--output='+join_paths(builddir_base, 'ghax.jar'), ghax_jar.full_path()])

# test-runner.jar
subdir('src/test-runner')

test_runner_dex = custom_target('test_runner.jar', input: [test_runner_jar], output: ['test_runner.jar'],
              install: true,
              install_dir : get_option('libdir') / 'java/dex/android_translation_layer',
              command: ['dx', '--dex', '--incremental', '--output='+join_paths(builddir_base, 'test_runner.jar'), test_runner_jar.full_path()])

#framework-res.apk
subdir('res/framework-res')

install_data([
             	'res/fonts.xml'
             ],
             install_dir: join_paths(get_option('prefix'), get_option('datadir')) + '/atl/system/etc')

# settings single apps need, read by android.atl.AppDefaults next to api-impl.jar
# (also in the build directory, for RUN_FROM_BUILDDIR)
configure_file(input: 'res/app-defaults.txt', output: 'app-defaults.txt', copy: true,
               install: true,
               install_dir: get_option('libdir') / 'java/dex/android_translation_layer')

# opening an apk file asks to install it, see --install-ask
install_data('res/desktop/com.gitlab.android_translation_layer.install.desktop',
             install_dir: join_paths(get_option('prefix'), get_option('datadir'), 'applications'))

# system timer that wakes the phone for Android alarms, see docs/decisions/wake-windows.md
# (installed, not enabled: the owner enables it)
install_data(['res/wake/atl-wake.timer', 'res/wake/atl-wake.service'],
             install_dir: join_paths(get_option('prefix'), 'lib', 'systemd', 'system'))

# the installer service for app stores in their own Flatpak, see docs/installing-apps.md
installer_service_resources = gnome.compile_resources('installer-service-resources',
                                                     'src/installer-service/installer-service.gresource.xml',
                                                     source_dir: 'src/installer-service')
executable('atl-installer-service', ['src/installer-service/atl-installer-service.c', 'src/installer-service/caller.c', installer_service_resources],
           dependencies: [dependency('gio-unix-2.0')],
           install: true,
           install_dir: join_paths(get_option('prefix'), get_option('libexecdir'), 'android-translation-layer'),
           c_args: ['-DINSTALL_BINDIR="' + join_paths(get_option('prefix'), get_option('bindir')) + '"'])
# runtime permissions for every app Flatpak: its own process, see permissions.c
# Contact Scopes read the host's address books from evolution-data-server; without it apps see no contacts
libebook_dep = dependency('libebook-1.2', required: false)
executable('atl-permission-service', ['src/installer-service/permissions.c', 'src/installer-service/auth.c', 'src/installer-service/caller.c',
                                      'src/installer-service/contacts.c', installer_service_resources],
           dependencies: [dependency('gio-unix-2.0'), libebook_dep],
           install: true,
           install_dir: join_paths(get_option('prefix'), get_option('libexecdir'), 'android-translation-layer'),
           c_args: ['-DINSTALL_BINDIR="' + join_paths(get_option('prefix'), get_option('bindir')) + '"'] +
                   (libebook_dep.found() ? ['-DHAVE_EBOOK'] : []))
# the polkit action the permission service checks when an app asks the owner to confirm it is them
install_data('res/polkit/de.nexumia.atl.policy',
             install_dir: join_paths(get_option('prefix'), get_option('datadir'), 'polkit-1', 'actions'))
configure_file(input: 'src/installer-service/de.nexumia.atl.Installer.service.in',
               output: 'de.nexumia.atl.Installer.service',
               configuration: {'libexecdir': join_paths(get_option('prefix'), get_option('libexecdir'))},
               install_dir: join_paths(get_option('prefix'), get_option('datadir'), 'dbus-1', 'services'))
configure_file(input: 'src/installer-service/de.nexumia.atl.Permissions.service.in',
               output: 'de.nexumia.atl.Permissions.service',
               configuration: {'libexecdir': join_paths(get_option('prefix'), get_option('libexecdir'))},
               install_dir: join_paths(get_option('prefix'), get_option('datadir'), 'dbus-1', 'services'))

# builds an app's own Flatpak, see --install-flatpak
install_data('flatpak/make-app.sh', rename: 'make-app-flatpak',
             install_dir: join_paths(get_option('prefix'), get_option('libexecdir'), 'android-translation-layer'),
             install_mode: 'rwxr-xr-x')
# its pulse server without recording, see flatpak/microphone/
install_data('flatpak/microphone/atl-pulse-norecord.conf', 'flatpak/microphone/atl-pulse-norecord.service',
             install_dir: join_paths(get_option('datadir'), 'android-translation-layer', 'microphone'))
# moves those Flatpaks to the installed engine, see flatpak/update-apps.sh
install_data('flatpak/update-apps.sh', rename: 'update-app-flatpaks',
             install_dir: join_paths(get_option('prefix'), get_option('libexecdir'), 'android-translation-layer'),
             install_mode: 'rwxr-xr-x')
install_data('flatpak/update-apps/atl-update-apps.service', 'flatpak/update-apps/atl-update-apps.path',
             install_dir: join_paths(get_option('datadir'), 'android-translation-layer', 'update-apps'))
# compiles those Flatpaks in the background after an engine update or an install, see flatpak/compile-apps.sh
install_data('flatpak/compile-apps.sh', rename: 'compile-app-flatpaks',
             install_dir: join_paths(get_option('prefix'), get_option('libexecdir'), 'android-translation-layer'),
             install_mode: 'rwxr-xr-x')
install_data('flatpak/compile-apps/atl-compile-apps.service', 'flatpak/compile-apps/atl-compile-apps.timer',
             install_dir: join_paths(get_option('datadir'), 'android-translation-layer', 'compile-apps'))

# the user's push server for the host's UnifiedPush distributor, see docs/push.md
install_data('src/push/atl-push-server.sh', rename: 'atl-push-server',
             install_dir: get_option('bindir'),
             install_mode: 'rwxr-xr-x')

#tools
subdir('tools/jni_upcall_gen')

upcalls_header_tgt = custom_target('upcalls.h', input: [hax_jar, 'extern_upcalls.txt'], output: ['upcalls.h'],
                                   command: [jni_upcall_gen[0], '--jar-file', '@INPUT0@', '-d', meson.current_build_dir()+'/upcalls.h',
                                             '--classpath', bootclasspath, '--short-class-names', '@INPUT1@'])

upcalls_header = declare_dependency(sources: upcalls_header_tgt)

# conformance.apk and the test that runs it in ATL (docs/conformance-tests.md)
subdir('tests/conformance')

# camera2 against virtual PipeWire cameras (docs/camera.md#tests)
subdir('tests/camera')

# android.atl.AppDefaults on a plain JVM, and res/app-defaults.txt itself
test('app-defaults', find_program('tests/app-defaults/run.sh'), args: [meson.current_build_dir() / 'app-defaults-test'], suite: 'tools')
# android.nfc.Type2Tag (NDEF from a Type 2 tag) on a plain JVM
test('nfc-type2', find_program('tests/nfc-type2/run.sh'), args: [meson.current_build_dir() / 'nfc-type2-test'], suite: 'tools')

# the app's locales from the host's locale variables (src/main-executable/host_locale.c)
test('host-locale', executable('host-locale-test', ['tests/host-locale/test.c', 'src/main-executable/host_locale.c'],
                               dependencies: dependency('glib-2.0'), build_by_default: false), suite: 'tools')

# the domain filter: block list, rules, lookups, connections and the log (docs/domain-filter.md)
test('domain-filter', executable('domain-filter-test', ['tests/domain-filter/test.c', 'src/main-executable/domain_hooks.c', 'src/domain-filter/domain_filter.c'],
                                 dependencies: [dependency('glib-2.0'), dependency('dl')], build_by_default: false),
     args: [meson.current_source_dir() / 'tests/domain-filter'], suite: 'tools')

# every ATL_* environment variable is documented (docs/environment-variables.md)
test('env-docs', find_program('tools/check-env-docs.sh'), suite: 'tools')

# api-impl.jar with the stub log: every framework stub calls android.atl.StubLog.hit(),
# which prints it when ATL_STUB_LOG is set (docs/stub-log.md)
if get_option('stub_log')
	subdir('tools/stub_log_gen')
	custom_target('api-impl.jar', build_by_default: true, input: [hax_stublog_jar], output: ['api-impl.jar'],
	              install: true,
	              install_dir : get_option('libdir') / 'java/dex/android_translation_layer',
	              command: ['dx', '--dex', '--incremental', '--output='+join_paths(builddir_base, 'api-impl.jar'), hax_stublog_jar.full_path()])
endif

# TODO: switch everything over from relative paths and move this to src/shared_includes
shared_includes_dir = include_directories('src/api-impl-jni/')

# libandroid
libandroid_so = shared_library('android', [
                                          	'src/libandroid/asset_manager.c',
                                          	'src/libandroid/bitmap.c',
                                          	'src/libandroid/configuration.c',
                                          	'src/libandroid/egl.c',
                                          	'src/libandroid/hardware_buffer.c',
                                          	'src/libandroid/input.c',
                                          	'src/libandroid/looper.c',
                                          	'src/libandroid/media.c',
                                          	'src/libandroid/native_window.c',
                                          	'src/libandroid/sensor.c',
                                          	'src/libandroid/sharedmem.c',
                                          	'src/libandroid/trace.c',
                                          ],
                                          include_directories: shared_includes_dir,
                                          install: true,
                                          soversion: 0,
                                          dependencies: [
                                          	dependency('gtk4'), dependency('jni'), dependency('vulkan'), dependency('openxr').partial_dependency(includes: true),
                                          	art_incdir_dep, upcalls_header
                                          ],
                                          c_args: [
                                          	'-D_LARGEFILE64_SOURCE',
                                          ],
                                          link_args : [
                                          	'-Wl,-z,lazy',  # outdated Nvidia driver version 340 lacks EGL symbols
                                          ])

wayland_protos_dep = dependency('wayland-protocols', version: '>=1.12')

# wayland protocols for osk
subdir('protocol')

libtranslationlayer_so = shared_library('translation_layer_main', [
                                                                  	'src/api-impl-jni/android_app_NativeActivity.c',
                                                                  	'src/api-impl-jni/android_content_res_AssetManager.c',
                                                                  	'src/api-impl-jni/android_opengl_GLES20.c',
                                                                  	'src/api-impl-jni/android_opengl_GLUtils.c',
                                                                  	'src/api-impl-jni/android_os_Environment.c',
                                                                  	'src/api-impl-jni/android_os_MemoryFile.c',
                                                                  	'src/api-impl-jni/android_os_MessageQueue.c',
                                                                  	'src/api-impl-jni/android_os_SystemClock.c',
                                                                  	'src/api-impl-jni/android_os_Vibrator.c',
                                                                  	'src/api-impl-jni/telephony/android_telephony_TelephonyManager.c',
                                                                  	'src/api-impl-jni/android_util_Log.c',
                                                                  	'src/api-impl-jni/bluetooth/android_bluetooth_BlueZ.c',
                                                                  	'src/api-impl-jni/android_view_Window.c',
                                                                  	'src/api-impl-jni/accounts/android_accounts_AccountManager.c',
                                                                  	'src/api-impl-jni/app/android_app_Activity.c',
                                                                  	'src/api-impl-jni/app/android_app_AlertDialog.c',
                                                                  	'src/api-impl-jni/app/android_app_Dialog.c',
                                                                  	'src/api-impl-jni/app/android_app_NotificationManager.c',
                                                                  	'src/api-impl-jni/app/android_app_Service.c',
                                                                  	'src/api-impl-jni/app/android_service_notification_NotificationListenerService.c',
                                                                  	'src/api-impl-jni/app/android_app_WallpaperManager.c',
                                                                        'src/api-impl-jni/android_inputmethodservice_InputMethodService.c',
                                                                  	'src/api-impl-jni/AssetInputStream.c',
                                                                  	'src/api-impl-jni/audio/android_media_AudioManager.c',
                                                                  	'src/api-impl-jni/audio/android_media_AudioRecord.c',
                                                                  	'src/api-impl-jni/audio/android_media_AudioTrack.c',
                                                                  	'src/api-impl-jni/audio/audio.c',
                                                                  	'src/api-impl-jni/com_google_android_gles_jni_GLImpl.c',
                                                                  	'src/api-impl-jni/content/android_atl_ATLSaveDialog.c',
                                                                  	'src/api-impl-jni/content/android_atl_ATLAuth.c',
                                                                  	'src/api-impl-jni/content/android_atl_ATLPermissions.c',
                                                                  	'src/api-impl-jni/content/android_content_ClipboardManager.c',
                                                                  	'src/api-impl-jni/content/android_content_ContentResolver.c',
                                                                  	'src/api-impl-jni/content/android_content_Context.c',
                                                                  	'src/api-impl-jni/content/android_content_pm_PackageInstaller.c',
                                                                  	'src/api-impl-jni/content/android_content_res_XmlBlock.c',
                                                                  	'src/api-impl-jni/database/android_database_SQLiteCommon.c',
                                                                  	'src/api-impl-jni/database/android_database_SQLiteConnection.c',
                                                                  	'src/api-impl-jni/database/android_database_SQLiteGlobal.c',
                                                                  	'src/api-impl-jni/egl/com_google_android_gles_jni_EGLImpl.c',
                                                                  	'src/api-impl-jni/graphics/NinePatchPaintable.c',
                                                                  	'src/api-impl-jni/graphics/NinePatchPaintable.c',
                                                                  	'src/api-impl-jni/graphics/android_atl_GskCanvas.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Bitmap.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_BitmapFactory.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Matrix.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Paint.c',
																		  	'src/api-impl-jni/graphics/text_paint.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Typeface.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Path.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_PathMeasure.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_Region.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_RuntimeShader.c',
                                                                  	'src/api-impl-jni/graphics/android_view_RenderNode.c',
                                                                  	'src/api-impl-jni/graphics/node_patch.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_drawable_Drawable.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_drawable_DrawableContainer.c',
                                                                  	'src/api-impl-jni/graphics/android_graphics_drawable_NinePatchDrawable.c',
                                                                  	'src/api-impl-jni/location/android_location_LocationManager.c',
                                                                  	'src/api-impl-jni/media/android_media_MediaCodec.c',
                                                                  	'src/api-impl-jni/media/android_media_MediaDrm.c',
                                                                  	'src/api-impl-jni/media/android_media_session_MediaSession.c',
                                                                  	'src/api-impl-jni/net/android_net_ConnectivityManager.c',
                                                                  	'src/api-impl-jni/os/android_atl_GVariantBuilderParcel.c',
                                                                  	'src/api-impl-jni/os/android_atl_GVariantIterParcel.c',
                                                                  	'src/api-impl-jni/os/android_os_PowerManager.c',
                                                                  	'src/api-impl-jni/os/android_os_Process.c',
                                                                  	'src/api-impl-jni/security/android_security_keystore_AndroidKeyStore.c',
                                                                  	'src/api-impl-jni/sensors/android_hardware_SensorManager.c',
                                                                  	'src/api-impl-jni/nfc/android_nfc_PcscBackend.c',
                                                                  	'src/api-impl-jni/text/android_text_Layout.c',
                                                                  	'src/api-impl-jni/util.c',
                                                                  	'src/api-impl-jni/handle_cache.c',
                                                                  	'src/api-impl-jni/views/AndroidLayout.c',
                                                                  	'src/api-impl-jni/views/android_view_inputmethod_InputMethodManager.c',
                                                                  	'src/api-impl-jni/views/android_view_View.c',
                                                                  	'src/api-impl-jni/views/android_view_ViewGroup.c',
                                                                  	'src/api-impl-jni/views/android_view_ViewTreeObserver.c',
                                                                  	'src/api-impl-jni/views/android_view_WindowManagerImpl.c',
                                                                  	'src/api-impl-jni/widgets/WrapperWidget.c',
                                                                  	'src/api-impl-jni/widgets/atl_rotate_box.c',
                                                                  	'src/api-impl-jni/widgets/android_view_SurfaceView.c',
                                                                  	'src/api-impl-jni/widgets/android_webkit_WebView_widget.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_Button.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_CheckBox.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_CompoundButton.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_DatePicker.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_EditText.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_ImageButton.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_ImageView.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_PopupMenu.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_PopupWindow.c',
                                                                  	'src/api-impl-jni/widgets/android_atl_FloatingActionMode.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_Progressbar.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_RadioButton.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_ScrollView.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_Spinner.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_SeekBar.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_TextView.c',
                                                                  	'src/api-impl-jni/widgets/android_widget_TimePicker.c',
                                                                  	mpris,
                                                                  	portal_openuri,
                                                                  	portal_email,
                                                                  	unifiedpush_distributor,
                                                                  	unifiedpush_connector,
                                                                        wl_proto_headers,
                                                                        wl_proto_sources,
                                                                        extra_jni_srcs,
                                                                  ] + marshal_files,
                                                                  include_directories: shared_includes_dir,
                                                                  install: true,
                                                                  install_dir : get_option('libdir') / 'java/dex/android_translation_layer/natives',
                                                                  install_rpath: '$ORIGIN/:' + get_option('prefix') / get_option('libdir') / 'art',
                                                                  dependencies: [
                                                                        extra_deps,
                                                                  	dependency('gtk4', version: '>=4.14'), dependency('gl'), dependency('egl'), dependency('wayland-client'), dependency('jni'),
                                                                  	dependency('libportal'), dependency('sqlite3'), dependency('libavcodec', version: '>=59'), dependency('libdrm'),
                                                                  	dependency('gudev-1.0'), dependency('xkbcommon'), dependency('libswscale'), dependency('fontconfig'), dependency('pangoft2'), dependency('pangocairo'), dependency('libsecret-1'),
                                                                        libart_dep, wayland_protos_dep, upcalls_header
                                                                  ],
                                                                  link_with: [ libandroid_so ],
                                                                  link_args: [
                                                                  	'-lasound'
                                                                  ],
                                                                  c_args: [
                                                                  	'-D_LARGEFILE64_SOURCE',
                                                                  ])

# SoundPool and MediaPlayer in their own library: SoundPool.java and
# MediaPlayer.java load it on first use, so apps without sound do not load
# libavformat or initialise GStreamer and its plugins. Short sounds are decoded with libavformat and
# mixed into one ALSA stream (atl_mixer), long media play through GStreamer.
media_deps = [
	dependency('glib-2.0'), dependency('gtk4', version: '>=4.14'), dependency('jni'),
	dependency('libavformat'), dependency('libavcodec', version: '>=59'), dependency('libswresample'), dependency('libavutil'),
]
shared_library('translation_layer_media', [
                                          	'src/api-impl-jni/audio/android_media_SoundPool.c',
                                          	'src/api-impl-jni/audio/atl_mixer.c',
                                          	'src/api-impl-jni/audio/atl_player.c',
                                          	'src/api-impl-jni/audio/atl_sound.c',
                                          	'src/api-impl-jni/media/android_media_MediaPlayer.c',
                                          ],
                                          include_directories: shared_includes_dir,
                                          install: true,
                                          install_dir : get_option('libdir') / 'java/dex/android_translation_layer/natives',
                                          install_rpath: '$ORIGIN/:' + get_option('prefix') / get_option('libdir') / 'art',
                                          dependencies: media_deps + [ dependency('gstreamer-1.0'), libart_dep, upcalls_header ],
                                          link_with: [ libtranslationlayer_so ],
                                          link_args: [ '-lasound' ],
                                          c_args: [
                                          	'-D_LARGEFILE64_SOURCE',
                                          ])

# the decoder and the mixer without ALSA or Java (tests/sound/test.c)
test('sound', executable('sound-test', ['tests/sound/test.c', 'src/api-impl-jni/audio/atl_mixer.c', 'src/api-impl-jni/audio/atl_sound.c'],
                         dependencies: media_deps, link_args: [ '-lasound' ], build_by_default: false), suite: 'tools')
# the player called from a second thread around the end of the playback (tests/sound/player-test.c)
test('player', executable('player-test', ['tests/sound/player-test.c', 'src/api-impl-jni/audio/atl_mixer.c', 'src/api-impl-jni/audio/atl_player.c', 'src/api-impl-jni/audio/atl_sound.c'],
                          dependencies: media_deps + [ dependency('gstreamer-1.0') ], link_args: [ '-lasound' ], build_by_default: false), suite: 'tools', timeout: 120)

# camera2 on PipeWire in its own library: AtlCameraNative.java loads it on first use
shared_library('translation_layer_camera', [
                                           	'src/api-impl-jni/camera/android_hardware_camera2_AtlCameraNative.c',
                                           	'src/api-impl-jni/camera/atl_camera.c',
                                           ],
                                           include_directories: shared_includes_dir,
                                           install: true,
                                           install_dir : get_option('libdir') / 'java/dex/android_translation_layer/natives',
                                           install_rpath: '$ORIGIN/:' + get_option('prefix') / get_option('libdir') / 'art',
                                           dependencies: [
                                           	dependency('glib-2.0'), dependency('gtk4', version: '>=4.14'), dependency('jni'),
                                           	dependency('gstreamer-1.0'), dependency('gstreamer-video-1.0'), dependency('libportal'), upcalls_header,
                                           ],
                                           link_with: [ libtranslationlayer_so ],
                                           c_args: [
                                           	'-D_LARGEFILE64_SOURCE',
                                           ])

atl_webkit_extension_dir = get_option('libdir') / 'android_translation_layer/webkit-extension'

# the WebView glue in its own library: WebView.java loads it before the first
# page, so apps without a WebView page do not load WebKit and its dependencies
shared_library('translation_layer_webkit', [
                                           	'src/api-impl-jni/widgets/android_webkit_WebView.c',
                                           	'src/api-impl-jni/widgets/android_webkit_CookieManager.c',
                                           ],
                                           include_directories: shared_includes_dir,
                                           install: true,
                                           install_dir : get_option('libdir') / 'java/dex/android_translation_layer/natives',
                                           install_rpath: '$ORIGIN/:' + get_option('prefix') / get_option('libdir') / 'art',
                                           dependencies: [
                                           	dependency('gtk4', version: '>=4.14'), dependency('gio-unix-2.0'), dependency('jni'), dependency('webkitgtk-6.0'),
                                           	libart_dep, upcalls_header
                                           ],
                                           link_with: [ libtranslationlayer_so ],
                                           c_args: [
                                           	'-D_LARGEFILE64_SOURCE',
                                           	'-DATL_WEBKIT_EXTENSION_DIR="' + get_option('prefix') / atl_webkit_extension_dir + '"',
                                           ])

# loaded by WebKit's web processes: the user agent an app sets where WebKit's own setting
# refuses it (src/webkit-extension/atl-webkit-extension.c)
shared_module('atl-webkit-extension', ['src/webkit-extension/atl-webkit-extension.c', 'src/domain-filter/domain_filter.c'],
              dependencies: [ dependency('webkitgtk-web-process-extension-6.0') ],
              c_args: ['-DINSTALL_DATADIR="' + get_option('prefix') / get_option('datadir') + '"'],
              install: true,
              install_dir: atl_webkit_extension_dir)

# suggested rules per app, shown on App info's Servers page (res/domain-rules/README)
install_subdir('res/domain-rules', install_dir: get_option('datadir') / 'atl', exclude_files: ['README'])

# base domains on App info's Servers page (src/main-executable/servers_page.c); without it the last two labels
libpsl_dep = dependency('libpsl', required: false)

# atl.gresources.xml
resources = gnome.compile_resources('com.gitlab.android_translation_layer.android_translation_layer', files('src/main-executable/atl.gresource.xml'))

executable('android-translation-layer', [
                                        	'src/main-executable/main.c',
                                        	'src/main-executable/prompt_page.c',
                                        	'src/main-executable/app_info.c',
                                        	'src/main-executable/android_apps.c',
                                        	'src/main-executable/actions.c',
                                        	'src/main-executable/back_button.c',
                                        	'src/main-executable/navigation.c',
                                        	'src/main-executable/memory.c',
                                        	'src/main-executable/bionic_compat.c',
                                        	'src/main-executable/host_locale.c',
                                        	'src/main-executable/libc_bio_path_overrides.c',
                                        	'src/main-executable/domain_hooks.c',
                                        	'src/main-executable/servers_page.c',
                                        	'src/domain-filter/domain_filter.c',
                                        	resources
                                        ],
                                        include_directories: shared_includes_dir,
                                        install: true,
                                        dependencies: [
                                        	dependency('gtk4'), dependency('jni'), declare_dependency(link_with: libtranslationlayer_so), libart_dep, dependency('dl'), libdl_bio_dep, libc_bio_dep, dependency('libportal'), dependency('fontconfig'), dependency('libadwaita-1'), upcalls_header, libpsl_dep,
                                        	cc.find_library('m', required: false) # round() and fmin() are calls on x86_64
                                        ],
                                        link_args: [
                                        	'-rdynamic'
                                        ],
                                        install_rpath: get_option('prefix') / get_option('libdir') / 'art' + ':' +
                                                       get_option('prefix') / get_option('libdir') / 'java/dex/android_translation_layer/natives',
                                        c_args: [
						'-DINSTALL_DATADIR="'+join_paths(get_option('prefix'), get_option('datadir'))+'"',
						'-DINSTALL_LIBEXECDIR="'+join_paths(get_option('prefix'), get_option('libexecdir'))+'"',
						libpsl_dep.found() ? '-DHAVE_LIBPSL' : '-DNO_LIBPSL',
                                        ])
