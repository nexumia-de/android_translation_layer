package android.opengl;

public class GLException extends RuntimeException {
	private final int error;

	public GLException(int error) {
		super("GL error " + error);
		this.error = error;
	}

	public GLException(int error, String message) {
		super(message);
		this.error = error;
	}

	int getError() {
		return error;
	}
}
