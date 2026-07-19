package org.jivesoftware.spark.ui.history;

import org.jivesoftware.spark.util.log.Log;

import java.text.MessageFormat;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.SignStyle;
import java.time.temporal.ChronoField;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * @author Vyacheslav Durin (nixspirit@gmail.com)
 * 
 *         Apr 17, 2013
 * @version 0.1
 */
public class HistoryMessage {

	private static final String EMPTY = "";
	private static final DateTimeFormatter dateFormat = new DateTimeFormatterBuilder()
			.appendPattern("yyyy-MM-dd HH:mm:ss.")
			.appendValue(ChronoField.MILLI_OF_SECOND, 1, 3, SignStyle.NOT_NEGATIVE)
			.appendLiteral(' ')
			.appendPattern("z")
			.toFormatter(Locale.getDefault())
			.withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter fromDateFormat = DateTimeFormatter
			.ofPattern("hh:mm:ss a", Locale.getDefault())
			.withZone(ZoneId.systemDefault());
	private static final MessageFormat contentFormat = new MessageFormat(
			"<font color=\"#0066CC\" style=\"font-weight: bold;\">({0}) {1}:</font> {2}<br />");
	private Element messageElement;
	private String to;
	private String from;
	private String body;
	private Date date;

	public HistoryMessage(Element messageEl) {
		this.messageElement = messageEl;

		String to = getElementValue(this.messageElement, "to");
		String from = getElementValue(this.messageElement, "from");
		String body = getElementValue(this.messageElement, "body");
		String date = getElementValue(this.messageElement, "date");

		setTo(to);
		setFrom(from);
		setBody(body);
		setDate(date);
	}

	public HistoryMessage() {
	}

	public HistoryMessage(HistoryMessage orig) {
        Objects.requireNonNull(orig);
		setTo(orig.getTo());
		setFrom(orig.getFrom());
		setBody(orig.getBody());
		setDate(orig.getDate());
		messageElement = orig.getXML();
	}

	/**
	 * @param to
	 *            the to to set
	 */
	public void setTo(String to) {
		this.to = to;
	}

	/**
	 * @param from
	 *            the from to set
	 */
	public void setFrom(String from) {
		this.from = from;
	}

	/**
	 * @param body
	 *            the body to set
	 */
	public void setBody(String body) {
		this.body = body;
	}

	/**
	 * @param date
	 *            the date to set
	 */
	public void setDate(Date date) {
		this.date = date;
	}

	/**
	 * @param date
	 *            the date to set
	 */
	public void setDate(String date) {
		this.date = parseHistoryDate(date);
	}

	/**
	 * @return the messageElement
	 */
	public Element getXML() {
		return messageElement;
	}

	/**
	 * @return the to
	 */
	public String getTo() {
		return to;
	}

	/**
	 * @return the from
	 */
	public String getFrom() {
		return from;
	}

	/**
	 * @return the body
	 */
	public String getBody() {
		return body;
	}

	/**
	 * @return the date
	 */
	public Date getDate() {
		return date;
	}

	public Date getNormalizedDate() {
		ZoneId zone = ZoneId.systemDefault();
		return Date.from(getDate().toInstant().atZone(zone).toLocalDate()
				.atStartOfDay(zone).toInstant());
	}

	public Date getNormalizedMonth() {
		ZoneId zone = ZoneId.systemDefault();
		return Date.from(getDate().toInstant().atZone(zone).toLocalDate()
				.withDayOfMonth(1).atStartOfDay(zone).toInstant());
	}

	public String getContent() {
		return contentFormat.format(new String[] { fromDateFormat.format(date.toInstant()),
				from, body });
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return "HistoryMessage to=" + to + ", from=" + from + ", body=" + body
				+ ", date=" + date + "]";
	}

	private static Date parseHistoryDate(String dateToParse) {
		try {
			return Date.from(ZonedDateTime.parse(dateToParse, dateFormat).toInstant());
		} catch (Exception e) {
			Log.error(e);
		}
		return new Date();
	}

	private static String getElementValue(Element element, String tag) {
		if (element == null || tag == null || EMPTY.equals(tag))
			return EMPTY;

		NodeList to = element.getElementsByTagName(tag);
		if (to.getLength() < 1)
			return EMPTY;
		Element el = (Element) to.item(0);
		if (el == null)
			return EMPTY;
		return el.getFirstChild().getNodeValue();
	}

}
