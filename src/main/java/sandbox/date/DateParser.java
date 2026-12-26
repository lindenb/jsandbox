package sandbox.date;

import java.sql.Timestamp;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import java.util.function.Function;

import sandbox.lang.StringUtils;

public class DateParser implements Function<String, Optional<Date>> {
	private final List< Function<String,Date>> delegates = new ArrayList<>();
	public DateParser() {
		this.delegates.add(S->{
		try {
	        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSSZ");
	        OffsetDateTime odt = OffsetDateTime.parse(S, formatter);
	        Date date = Date.from(odt.toInstant());
			return date;
			}
		catch(Throwable err) {
			return null;
			}});//2026-12-23T06:30:12.963000+0000
		
		//this.delegates.add(new SimpleDateFormatParser("yyyy-MM-dd'T'HH:mm:ssSSSSSSZ"));//2026-12-23T06:30:12.963000+0000
		this.delegates.add(new SimpleDateFormatParser("yyyy-MM-dd'T'HH:mm:ssXXX"));
		this.delegates.add(new SimpleDateFormatParser("EEE, dd MMM yyyy HH:mm:ss"));
		this.delegates.add(new SimpleDateFormatParser("yyyyMMdd"));
		this.delegates.add(new SimpleDateFormatParser("dd MMM yyyy HH:mm Z"));
		this.delegates.add(S->{
			try {
				final Timestamp t = Timestamp.valueOf(S);
				return new Date(t.getTime());
				}
			catch(Throwable err) {
				return null;
				}
			});
		}
	@Override
	public Optional<Date> apply(final String t) {
		return delegates.stream().map(P->P.apply(t)).filter(P->P!=null).findFirst();
		}
	

	private static class SimpleDateFormatParser
		implements Function<String,Date>
		{
		private final String fmtString;
		private final SimpleDateFormat fmt;
		SimpleDateFormatParser(final String format) {
			this.fmtString = format;
			this.fmt = new SimpleDateFormat(format);
			this.fmt.setLenient(true);
			this.fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
			}
		@Override
		public Date apply(final String t) {
			if(StringUtils.isBlank(t)) return null;
			try {
				final Date d= this.fmt.parse(t.replaceAll(" PST",""));
				return d;
				}
			catch(final ParseException err) {
				return null;
				}
			}
		@Override
		public String toString() {
			return fmtString;
			}
		}
}
