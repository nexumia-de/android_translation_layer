package android.text.format;

import android.util.TimeFormatException;
import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Deprecated Android wall-clock time class, implemented on top of java.util.Calendar.
 * Semantics follow AOSP: fields are lenient until normalize()/toMillis(), month is 0-based,
 * year is the full year, weekDay 0 = Sunday, yearDay 0-based.
 */
@Deprecated
public class Time {
	public static final String TIMEZONE_UTC = "UTC";
	public static final int EPOCH_JULIAN_DAY = 2440588;
	public static final int MONDAY_BEFORE_JULIAN_EPOCH = EPOCH_JULIAN_DAY - 3;

	public static final int SECOND = 1;
	public static final int MINUTE = 2;
	public static final int HOUR = 3;
	public static final int MONTH_DAY = 4;
	public static final int MONTH = 5;
	public static final int YEAR = 6;
	public static final int WEEK_DAY = 7;
	public static final int YEAR_DAY = 8;
	public static final int WEEK_NUM = 9;

	public static final int SUNDAY = 0;
	public static final int MONDAY = 1;
	public static final int TUESDAY = 2;
	public static final int WEDNESDAY = 3;
	public static final int THURSDAY = 4;
	public static final int FRIDAY = 5;
	public static final int SATURDAY = 6;

	public boolean allDay;
	public int second;
	public int minute;
	public int hour;
	public int monthDay;
	public int month;
	public int year;
	public int weekDay;
	public int yearDay;
	public int isDst;
	public long gmtoff;
	public String timezone;

	public Time(String timezoneId) {
		if (timezoneId == null)
			throw new NullPointerException("timezoneId is null!");
		clear(timezoneId);
	}

	public Time() {
		this(TimeZone.getDefault().getID());
	}

	public Time(Time other) {
		set(other);
	}

	public static String getCurrentTimezone() {
		return TimeZone.getDefault().getID();
	}

	public void clear(String timezoneId) {
		if (timezoneId == null)
			throw new NullPointerException("timezone is null!");
		this.timezone = timezoneId;
		this.allDay = false;
		this.second = 0;
		this.minute = 0;
		this.hour = 0;
		this.monthDay = 0;
		this.month = 0;
		this.year = 0;
		this.weekDay = 0;
		this.yearDay = 0;
		this.gmtoff = 0;
		this.isDst = -1;
	}

	private TimeZone tz() {
		return TimeZone.getTimeZone(timezone);
	}

	private void calendarToFields(Calendar c) {
		year = c.get(Calendar.YEAR);
		month = c.get(Calendar.MONTH);
		monthDay = c.get(Calendar.DAY_OF_MONTH);
		hour = c.get(Calendar.HOUR_OF_DAY);
		minute = c.get(Calendar.MINUTE);
		second = c.get(Calendar.SECOND);
		weekDay = c.get(Calendar.DAY_OF_WEEK) - 1;
		yearDay = c.get(Calendar.DAY_OF_YEAR) - 1;
		int dst = c.get(Calendar.DST_OFFSET);
		isDst = dst != 0 ? 1 : 0;
		gmtoff = (c.get(Calendar.ZONE_OFFSET) + dst) / 1000;
	}

	public long normalize(boolean ignoreDst) {
		long millis = toMillis(ignoreDst);
		set(millis);
		return millis;
	}

	public void switchTimezone(String timezone) {
		long millis = toMillis(true);
		this.timezone = timezone;
		set(millis);
	}

	public int getActualMaximum(int field) {
		switch (field) {
			case SECOND:
				return 59;
			case MINUTE:
				return 59;
			case HOUR:
				return 23;
			case MONTH_DAY:
				return new GregorianCalendar(year, month, 1).getActualMaximum(Calendar.DAY_OF_MONTH);
			case MONTH:
				return 11;
			case YEAR:
				return 2037;
			case WEEK_DAY:
				return 6;
			case YEAR_DAY:
				return new GregorianCalendar().isLeapYear(year) ? 365 : 364;
			case WEEK_NUM:
				throw new RuntimeException("WEEK_NUM not implemented");
			default:
				throw new RuntimeException("bad field=" + field);
		}
	}

	public static int compare(Time a, Time b) {
		if (a == null)
			throw new NullPointerException("a == null");
		if (b == null)
			throw new NullPointerException("b == null");
		return Long.compare(a.toMillis(true), b.toMillis(true));
	}

	public boolean before(Time that) {
		return compare(this, that) < 0;
	}

	public boolean after(Time that) {
		return compare(this, that) > 0;
	}

	public void setToNow() {
		set(System.currentTimeMillis());
	}

	public long toMillis(boolean ignoreDst) {
		if (allDay) {
			hour = 0;
			minute = 0;
			second = 0;
		}
		GregorianCalendar c = new GregorianCalendar(tz(), Locale.US);
		c.clear();
		c.setLenient(true);
		c.set(year, month, monthDay, hour, minute, second);
		return c.getTimeInMillis();
	}

	public void set(long millis) {
		allDay = false;
		GregorianCalendar c = new GregorianCalendar(tz(), Locale.US);
		c.setTimeInMillis(millis);
		calendarToFields(c);
	}

	public void set(Time that) {
		this.timezone = that.timezone;
		this.allDay = that.allDay;
		this.second = that.second;
		this.minute = that.minute;
		this.hour = that.hour;
		this.monthDay = that.monthDay;
		this.month = that.month;
		this.year = that.year;
		this.weekDay = that.weekDay;
		this.yearDay = that.yearDay;
		this.isDst = that.isDst;
		this.gmtoff = that.gmtoff;
	}

	public void set(int second, int minute, int hour, int monthDay, int month, int year) {
		this.allDay = false;
		this.second = second;
		this.minute = minute;
		this.hour = hour;
		this.monthDay = monthDay;
		this.month = month;
		this.year = year;
		this.weekDay = 0;
		this.yearDay = 0;
		this.isDst = -1;
		this.gmtoff = 0;
	}

	public void set(int monthDay, int month, int year) {
		set(0, 0, 0, monthDay, month, year);
		this.allDay = true;
	}

	/** ISO 8601 week number (weeks start on Monday, week 1 contains the first Thursday). */
	public int getWeekNumber() {
		int closestThursday = yearDay + 3 - ((weekDay + 6) % 7);
		if (closestThursday >= 0 && closestThursday <= 364)
			return closestThursday / 7 + 1;
		Time temp = new Time(this);
		temp.monthDay += 3 - ((weekDay + 6) % 7);
		temp.normalize(true);
		return temp.yearDay / 7 + 1;
	}

	public static int getJulianDay(long millis, long gmtoffSeconds) {
		long julianDay = Math.floorDiv(millis + gmtoffSeconds * 1000, 86400000L);
		return (int)julianDay + EPOCH_JULIAN_DAY;
	}

	public long setJulianDay(int julianDay) {
		long millis = (julianDay - EPOCH_JULIAN_DAY) * 86400000L;
		set(millis);
		int approximateDay = getJulianDay(millis, gmtoff);
		monthDay += julianDay - approximateDay;
		hour = 0;
		minute = 0;
		second = 0;
		return normalize(true);
	}

	public static int getWeeksSinceEpochFromJulianDay(int julianDay, int firstDayOfWeek) {
		int diff = THURSDAY - firstDayOfWeek;
		if (diff < 0)
			diff += 7;
		int refDay = EPOCH_JULIAN_DAY - diff;
		return (julianDay - refDay) / 7;
	}

	public static int getJulianMondayFromWeeksSinceEpoch(int week) {
		return MONDAY_BEFORE_JULIAN_EPOCH + week * 7;
	}

	public static boolean isEpoch(Time time) {
		return getJulianDay(time.toMillis(true), 0) == EPOCH_JULIAN_DAY;
	}

	/* ---- parsing ---- */

	/** Parses RFC 2445 "YYYYMMDD" or "YYYYMMDDTHHMMSS[Z]". Returns true if the string was in UTC. */
	public boolean parse(String s) {
		if (s == null)
			throw new NullPointerException("time string is null");
		int len = s.length();
		if (len < 8)
			throw new TimeFormatException("String is too short: \"" + s + "\" Expected at least 8 characters.");
		boolean inUtc = false;
		int y = digits(s, 0, 4);
		int mo = digits(s, 4, 2) - 1;
		int d = digits(s, 6, 2);
		int h = 0, mi = 0, se = 0;
		boolean isAllDay = true;
		if (len > 8) {
			if (len < 15)
				throw new TimeFormatException("String is too short: \"" + s + "\" If there are more than 8 characters there must be at least 15.");
			checkChar(s, 8, 'T');
			isAllDay = false;
			h = digits(s, 9, 2);
			mi = digits(s, 11, 2);
			se = digits(s, 13, 2);
			if (len > 15) {
				checkChar(s, 15, 'Z');
				inUtc = true;
			}
		}
		year = y;
		month = mo;
		monthDay = d;
		hour = h;
		minute = mi;
		second = se;
		allDay = isAllDay;
		weekDay = 0;
		yearDay = 0;
		isDst = -1;
		gmtoff = 0;
		if (inUtc)
			timezone = TIMEZONE_UTC;
		return inUtc;
	}

	/** Parses RFC 3339 "YYYY-MM-DD[THH:MM:SS[.fff][Z|(+|-)HH:MM]]". Returns true if a UTC offset was given (fields are then in UTC). */
	public boolean parse3339(String s) {
		if (s == null)
			throw new NullPointerException("time string is null");
		int len = s.length();
		if (len < 10)
			throw new TimeFormatException("String too short --- expected at least 10 characters.");
		boolean inUtc = false;
		int y = digits(s, 0, 4);
		checkChar(s, 4, '-');
		int mo = digits(s, 5, 2) - 1;
		checkChar(s, 7, '-');
		int d = digits(s, 8, 2);
		int h = 0, mi = 0, se = 0;
		boolean isAllDay = true;
		if (len >= 19) {
			checkChar(s, 10, 'T');
			isAllDay = false;
			h = digits(s, 11, 2);
			checkChar(s, 13, ':');
			mi = digits(s, 14, 2);
			checkChar(s, 16, ':');
			se = digits(s, 17, 2);
			int i = 19;
			if (i < len && s.charAt(i) == '.') {
				i++;
				while (i < len && Character.isDigit(s.charAt(i)))
					i++;
			}
			if (i < len) {
				char c = s.charAt(i);
				if (c == '+' || c == '-') {
					// local = UTC + offset  =>  UTC = local - offset
					int sign = c == '-' ? 1 : -1;
					int oh = digits(s, i + 1, 2);
					checkChar(s, i + 3, ':');
					int om = digits(s, i + 4, 2);
					h += sign * oh;
					mi += sign * om;
				} else if (c != 'Z' && c != 'z') {
					throw new TimeFormatException(String.format("Unexpected character 0x%02x at pos=%d.  Expected '+' or '-'", (int)c, i));
				}
				inUtc = true;
			}
		}
		year = y;
		month = mo;
		monthDay = d;
		hour = h;
		minute = mi;
		second = se;
		allDay = isAllDay;
		weekDay = 0;
		yearDay = 0;
		isDst = -1;
		gmtoff = 0;
		if (inUtc) {
			timezone = TIMEZONE_UTC;
			normalize(true);
		}
		return inUtc;
	}

	private static int digits(String s, int start, int count) {
		if (s.length() < start + count)
			throw new TimeFormatException("String too short");
		int v = 0;
		for (int i = start; i < start + count; i++) {
			char c = s.charAt(i);
			if (c < '0' || c > '9')
				throw new TimeFormatException("Parse error at pos=" + i);
			v = v * 10 + (c - '0');
		}
		return v;
	}

	private static void checkChar(String s, int pos, char expected) {
		if (s.length() <= pos || s.charAt(pos) != expected)
			throw new TimeFormatException(String.format("Unexpected character at pos=%d.  Expected '%c'.", pos, expected));
	}

	/* ---- formatting ---- */

	public String format2445() {
		StringBuilder sb = new StringBuilder(16);
		pad(sb, year, 4);
		pad(sb, month + 1, 2);
		pad(sb, monthDay, 2);
		if (allDay)
			return sb.toString();
		sb.append('T');
		pad(sb, hour, 2);
		pad(sb, minute, 2);
		pad(sb, second, 2);
		if (TIMEZONE_UTC.equals(timezone))
			sb.append('Z');
		return sb.toString();
	}

	public String format3339(boolean allDay) {
		if (allDay)
			return format("%Y-%m-%d");
		if (TIMEZONE_UTC.equals(timezone))
			return format("%Y-%m-%dT%H:%M:%S.000Z");
		String base = format("%Y-%m-%dT%H:%M:%S.000");
		String sign = gmtoff < 0 ? "-" : "+";
		int offset = (int)Math.abs(gmtoff);
		return String.format(Locale.US, "%s%s%02d:%02d", base, sign, offset / 3600, (offset % 3600) / 60);
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		pad(sb, year, 4);
		pad(sb, month + 1, 2);
		pad(sb, monthDay, 2);
		sb.append('T');
		pad(sb, hour, 2);
		pad(sb, minute, 2);
		pad(sb, second, 2);
		sb.append(timezone);
		sb.append(',').append(weekDay).append(',').append(yearDay).append(',').append(gmtoff).append(',').append(isDst).append(',').append(toMillis(false) / 1000);
		return sb.toString();
	}

	/** strftime-style formatting. */
	public String format(String format) {
		if (format == null)
			throw new NullPointerException("format is null");
		DateFormatSymbols dfs = DateFormatSymbols.getInstance(Locale.getDefault());
		StringBuilder sb = new StringBuilder();
		int len = format.length();
		for (int i = 0; i < len; i++) {
			char c = format.charAt(i);
			if (c != '%' || i + 1 >= len) {
				sb.append(c);
				continue;
			}
			char f = format.charAt(++i);
			// strftime flags/modifiers: skip them and use the default padding
			while ((f == '-' || f == '_' || f == '0' || f == '^' || f == '#' || f == 'E' || f == 'O') && i + 1 < len)
				f = format.charAt(++i);
			formatOne(sb, f, dfs);
		}
		return sb.toString();
	}

	private void formatOne(StringBuilder sb, char f, DateFormatSymbols dfs) {
		switch (f) {
			case 'a':
				sb.append(dfs.getShortWeekdays()[weekDay + 1]);
				break;
			case 'A':
				sb.append(dfs.getWeekdays()[weekDay + 1]);
				break;
			case 'b':
			case 'h':
				sb.append(dfs.getShortMonths()[month]);
				break;
			case 'B':
				sb.append(dfs.getMonths()[month]);
				break;
			case 'c':
				sb.append(format("%a %b %e %H:%M:%S %Y"));
				break;
			case 'C':
				pad(sb, year / 100, 2);
				break;
			case 'd':
				pad(sb, monthDay, 2);
				break;
			case 'D':
			case 'x':
				sb.append(format("%m/%d/%y"));
				break;
			case 'e':
				if (monthDay < 10)
					sb.append(' ');
				sb.append(monthDay);
				break;
			case 'F':
				sb.append(format("%Y-%m-%d"));
				break;
			case 'g':
				pad(sb, isoYear() % 100, 2);
				break;
			case 'G':
				sb.append(isoYear());
				break;
			case 'H':
				pad(sb, hour, 2);
				break;
			case 'I':
				pad(sb, hour12(), 2);
				break;
			case 'j':
				pad(sb, yearDay + 1, 3);
				break;
			case 'k':
				if (hour < 10)
					sb.append(' ');
				sb.append(hour);
				break;
			case 'l': {
				int h = hour12();
				if (h < 10)
					sb.append(' ');
				sb.append(h);
				break;
			}
			case 'm':
				pad(sb, month + 1, 2);
				break;
			case 'M':
				pad(sb, minute, 2);
				break;
			case 'n':
				sb.append('\n');
				break;
			case 'p':
				sb.append(dfs.getAmPmStrings()[hour < 12 ? 0 : 1]);
				break;
			case 'P':
				sb.append(dfs.getAmPmStrings()[hour < 12 ? 0 : 1].toLowerCase(Locale.getDefault()));
				break;
			case 'r':
				sb.append(format("%I:%M:%S %p"));
				break;
			case 'R':
				sb.append(format("%H:%M"));
				break;
			case 's':
				sb.append(toMillis(false) / 1000);
				break;
			case 'S':
				pad(sb, second, 2);
				break;
			case 't':
				sb.append('\t');
				break;
			case 'T':
			case 'X':
				sb.append(format("%H:%M:%S"));
				break;
			case 'u':
				sb.append(weekDay == 0 ? 7 : weekDay);
				break;
			case 'U':
				pad(sb, (yearDay + 7 - weekDay) / 7, 2);
				break;
			case 'V':
				pad(sb, getWeekNumber(), 2);
				break;
			case 'w':
				sb.append(weekDay);
				break;
			case 'W':
				pad(sb, (yearDay + 7 - ((weekDay + 6) % 7)) / 7, 2);
				break;
			case 'y':
				pad(sb, year % 100, 2);
				break;
			case 'Y':
				sb.append(year);
				break;
			case 'z': {
				long off = gmtoff;
				sb.append(off < 0 ? '-' : '+');
				off = Math.abs(off);
				pad(sb, (int)(off / 3600), 2);
				pad(sb, (int)((off % 3600) / 60), 2);
				break;
			}
			case 'Z':
				sb.append(tz().getDisplayName(isDst > 0, TimeZone.SHORT, Locale.getDefault()));
				break;
			case '%':
				sb.append('%');
				break;
			default:
				sb.append('%').append(f);
				break;
		}
	}

	private int hour12() {
		int h = hour % 12;
		return h == 0 ? 12 : h;
	}

	private int isoYear() {
		int week = getWeekNumber();
		if (month == 0 && week >= 52)
			return year - 1;
		if (month == 11 && week == 1)
			return year + 1;
		return year;
	}

	private static void pad(StringBuilder sb, int value, int width) {
		String s = Integer.toString(Math.abs(value));
		if (value < 0)
			sb.append('-');
		for (int i = s.length(); i < width; i++)
			sb.append('0');
		sb.append(s);
	}
}
