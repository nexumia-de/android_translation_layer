# hax.jar with a call to android.atl.StubLog.hit() in every stub. ASM is the
# one jni_upcall_gen uses: the given jars, the downloaded ones or xmvn5-resolve.
stub_log_asm = ['--vendored-deps', meson.project_build_root() / 'tools/jni_upcall_gen/vendored_deps']
if get_option('asm_jar_path') != '' and get_option('asm_tree_jar_path') != ''
	stub_log_asm += ['--asm', get_option('asm_jar_path'), '--asm-tree', get_option('asm_tree_jar_path')]
endif

hax_stublog_jar = custom_target('hax-stublog',
                                input: hax_jar,
                                output: 'hax-stublog.jar',
                                command: [find_program('python3'), files('run.py'),
                                          '--outdir', '@PRIVATE_DIR@', '--input', '@INPUT@', '--output', '@OUTPUT@'] + stub_log_asm,
                                depends: jni_upcall_gen,
                                depend_files: files('src/StubLogInstrumenter.java'))

# runs on a plain JVM, needs the tool dependencies of a finished build
test('stub-log',
     find_program('test/run.sh'),
     args: [meson.current_build_dir() / 'stub-log-test'] + stub_log_asm,
     suite: 'tools')
