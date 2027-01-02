# camera.apk: camera2 against virtual PipeWire cameras (docs/camera.md#tests)
camera_test_apk = custom_target('camera.apk',
	output: 'camera.apk',
	command: [find_program('python3'), files('../../tools/conformance/build-apk.py'),
	          '--src', meson.current_source_dir() / 'src',
	          '--manifest', files('AndroidManifest.xml'),
	          '--bootclasspath', bootclasspath,
	          '--classpath', hax_jar.full_path() + ':' + test_runner_jar.full_path(),
	          '--work', '@PRIVATE_DIR@', '--output', '@OUTPUT@'],
	depends: [hax_jar, test_runner_jar],
	depend_files: files('src/de/nexumia/atl/camera/CameraActivity.java', 'src/de/nexumia/atl/camera/CameraTest.java',
	                    'src/de/nexumia/atl/camera/CameraPortalTest.java',
	                    'AndroidManifest.xml', '../../tools/conformance/build-apk.py', '../../tools/conformance/axml.py'),
	build_by_default: true)

camera_mock_portal = executable('camera-mock-portal', 'mock-portal.c',
	dependencies: [dependency('gio-2.0'), dependency('gio-unix-2.0')])

test('camera',
     find_program('run.sh'),
     args: [meson.project_build_root()],
     depends: [camera_test_apk, camera_mock_portal, test_runner_dex],
     timeout: 300,
     suite: 'camera')
