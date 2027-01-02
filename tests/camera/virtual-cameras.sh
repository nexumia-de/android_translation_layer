# Sourced: two virtual PipeWire cameras with the properties of libcamera's, for tests without
# hardware (tests/camera/run.sh, tools/ci-smoke/camera.sh).
#
# virtual_cameras LOGDIR: in PIPEWIRE_RUNTIME_DIR (else XDG_RUNTIME_DIR), start PipeWire, a back camera (sensor orientation
# 90) and a front one (270) and, in place of a session manager, link the streams ATL opens to
# them with pw-link. The processes' ids are added to $pids.
virtual_camera() { # logdir, name, description, location, rotation
	pw-cli -m create-node spa-node-factory "{ factory.name=videotestsrc library.name=videotestsrc/libspa-videotestsrc \
		node.name=$2 node.description=\"$3\" media.class=Video/Source media.role=Camera object.linger=true \
		node.driver=true api.libcamera.location=$4 api.libcamera.rotation=$5 }" >"$1/$2.log" 2>&1 &
	pids="$pids $!"
}

virtual_cameras() {
	# Without a session manager nobody would grant a sandboxed client any permission, and it
	# would see no camera: load the access module with the socket open to everyone.
	mkdir -p "$1/pipewire-config/pipewire/pipewire.conf.d"
	cat >"$1/pipewire-config/pipewire/pipewire.conf.d/10-open.conf" <<-'CONF'
		context.properties = { module.access = false }
		context.modules = [
			{ name = libpipewire-module-access
			  args = { access.socket = { pipewire-0 = "unrestricted", pipewire-0-manager = "unrestricted" } } }
		]
	CONF
	XDG_CONFIG_HOME="$1/pipewire-config" pipewire >"$1/pipewire.log" 2>&1 &
	pids="$pids $!"
	for _ in $(seq 50); do
		[ -S "${PIPEWIRE_RUNTIME_DIR:-$XDG_RUNTIME_DIR}/pipewire-0" ] && break
		sleep 0.1
	done
	virtual_camera "$1" atl-test-front "Test Front Camera" front 90
	virtual_camera "$1" atl-test-back "Test Back Camera" back 270
	(
		while :; do
			for name in atl-test-front atl-test-back; do
				pw-link "$name" "atl-camera.$name" >/dev/null 2>&1 || true
			done
			sleep 0.2
		done
	) &
	pids="$pids $!"
}
