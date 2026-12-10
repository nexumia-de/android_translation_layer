# conformance.apk: instrumentation tests of framework behaviour that pass on
# Android and must pass in ATL (docs/conformance-tests.md). Built without the
# Android SDK; the same APK installs on a phone.
conformance_srcs = files(
	'src/de/nexumia/atl/conformance/AnimatorSetTest.java',
	'src/de/nexumia/atl/conformance/AutofillTest.java',
	'src/de/nexumia/atl/conformance/BundleParcelTest.java',
	'src/de/nexumia/atl/conformance/ConstantsTest.java',
	'src/de/nexumia/atl/conformance/DrawActivity.java',
	'src/de/nexumia/atl/conformance/ContextTest.java',
	'src/de/nexumia/atl/conformance/KeyListenerTest.java',
	'src/de/nexumia/atl/conformance/KeyframeTest.java',
	'src/de/nexumia/atl/conformance/LocaleTest.java',
	'src/de/nexumia/atl/conformance/MediaStoreTest.java',
	'src/de/nexumia/atl/conformance/PathThreadsTest.java',
	'src/de/nexumia/atl/conformance/ScrollViewTest.java',
	'src/de/nexumia/atl/conformance/SettingsTest.java',
	'src/de/nexumia/atl/conformance/TextLayoutTest.java',
	'src/de/nexumia/atl/conformance/TextViewTest.java',
	'src/de/nexumia/atl/conformance/TextWatcherTest.java',
	'src/de/nexumia/atl/conformance/TextureViewTest.java',
	'src/de/nexumia/atl/conformance/TransitionTest.java',
	'src/de/nexumia/atl/conformance/UriTest.java',
	'src/de/nexumia/atl/conformance/UtilTest.java',
	'src/de/nexumia/atl/conformance/ViewMatrixTest.java',
	'src/de/nexumia/atl/conformance/WebViewBridgeTest.java',
	'src/de/nexumia/atl/conformance/ViewRedrawTest.java',
	'src/de/nexumia/atl/conformance/ViewDrawTest.java',
	'src/de/nexumia/atl/conformance/WebSettingsTest.java',
)

conformance_apk = custom_target('conformance.apk',
	output: 'conformance.apk',
	command: [find_program('python3'), files('../../tools/conformance/build-apk.py'),
	          '--src', meson.current_source_dir() / 'src',
	          '--manifest', files('AndroidManifest.xml'),
	          '--bootclasspath', bootclasspath,
	          '--classpath', hax_jar.full_path() + ':' + test_runner_jar.full_path(),
	          '--work', '@PRIVATE_DIR@', '--output', '@OUTPUT@'],
	depends: [hax_jar, test_runner_jar],
	depend_files: [conformance_srcs, files('AndroidManifest.xml', '../../tools/conformance/build-apk.py', '../../tools/conformance/axml.py')],
	build_by_default: true)

test('conformance',
     find_program('../../tools/conformance/run.sh'),
     args: [meson.project_build_root()],
     depends: [conformance_apk, test_runner_dex],
     timeout: 600,
     suite: 'conformance')
