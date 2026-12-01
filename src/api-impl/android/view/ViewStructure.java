package android.view;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class ViewStructure {
	public static abstract class HtmlInfo {
		public abstract String getTag();

		public abstract java.util.List getAttributes();

		public static abstract class Builder {
			public abstract Builder addAttribute(String name, String value);

			public abstract HtmlInfo build();
		}
	}
}
