package android.telephony;

/* ATL never calls this; it exists so that app classes extending it load */
public class PhoneNumberFormattingTextWatcher implements android.text.TextWatcher {
	public PhoneNumberFormattingTextWatcher() {}

	public PhoneNumberFormattingTextWatcher(String countryCode) {}

	@Override
	public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

	@Override
	public void onTextChanged(CharSequence s, int start, int before, int count) {}

	@Override
	public void afterTextChanged(android.text.Editable s) {}
}
