package sandbox.tools.timeline;

import java.io.File;
import java.io.Writer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.beust.jcommander.Parameter;

import sandbox.Launcher;
import sandbox.Logger;
import sandbox.io.IOUtils;
import sandbox.svg.SVG;
import sandbox.tools.central.ProgramDescriptor;
import sandbox.xml.XmlUtils;
/** foreignObject ! */
public class TimeLineMaker  extends Launcher
	{
	//  https://stackoverflow.com/questions/9141871
	private static final Logger LOG = Logger.builder(TimeLineMaker.class).build();
	@Parameter(names={"-o","--output"},description=OUTPUT_OR_STANDOUT)
	private Path output = null;
	private static final int MARGIN_SIZE=5;
	
	private int drawing_width=  1_000;
	private Timeline main_timeline= null;
	private Map<String,Element> id2node=new HashMap<>();
	private final Model model = ModelFactory.createDefaultModel();
	
	
	private double toPixelBegin(final MyDate d) {
		return ((d.beginPadding().toDays() - main_timeline.getBeginDate().toDays())/(double)(main_timeline.getEndDate().toDays()-this.main_timeline.getBeginDate().toDays()))*this.drawing_width;
		}
	
	private double toPixelEnd(final MyDate d) {
		return ((d.endPadding().toDays()- main_timeline.getBeginDate().toDays())/(double)(main_timeline.getEndDate().toDays()-this.main_timeline.getBeginDate().toDays()))*this.drawing_width;
		}
	
	private class MyDate implements Comparable<MyDate>{
		int year;
		Short month;
		Short dayOfMonth;
		
		@Override
		public int compareTo(MyDate o) {
			int i = Integer.compare(this.year, o.year);
			if(i!=0) return i;
			i = Integer.compare(this.month==null?1:this.month.intValue(), o.month==null?1:o.month.intValue());
			if(i!=0) return i;
			i = Integer.compare(this.dayOfMonth==null?1:this.dayOfMonth.intValue(), o.dayOfMonth==null?1:o.dayOfMonth.intValue());
			if(i!=0) return i;
			return 0;
			}
		
		long toDays() {
			long n= year*365;
			if(month!=null) {
				n+= month.intValue()*30;
				if(dayOfMonth!=null) {
					n+= dayOfMonth.intValue();
					}
				}
			return n;
			}
		
		MyDate validate() {
			if(month!=null && (month.intValue()<1 || month.intValue()>12)) throw new IllegalArgumentException("Bad month in date:"+this);
			if(dayOfMonth!=null && (dayOfMonth.intValue()<1 || dayOfMonth.intValue()>31)) throw new IllegalArgumentException("Bad date in date:"+this);
			return this;
			}
		
		@Override
		public MyDate clone(){
			final MyDate cp = new MyDate();
			cp.year = this.year;
			cp.month = this.month;
			cp.dayOfMonth = this.dayOfMonth;
			return cp;
			}
		
		MyDate beginPadding() {
			final MyDate cp =clone();
			if(cp.month==null) {
				cp.month=1;
				}
			if(cp.dayOfMonth==null) {
				cp.dayOfMonth=1;
				}
			return cp;
			}
		
		MyDate endPadding() {
			MyDate cp =clone();
			if(cp.month==null) {
				cp.month=12;
				}
			if(cp.dayOfMonth==null) {
				cp.dayOfMonth=31;
				}
			return cp;
			}
		
		@Override
		public String toString() {
			StringBuilder sb=new StringBuilder();
			sb.append(year);
			if(month!=null) {
				sb.append("-");
				sb.append(month);
				if(dayOfMonth!=null) {
					sb.append("-");
					sb.append(dayOfMonth);
					}
				}
			return sb.toString();
			}
		}
	
	private abstract class ResourceWrapper {
		private final Resource rsrc;
		ResourceWrapper(final Resource rsrc) {
			this.rsrc=rsrc;
			}
		}
	
	private abstract class TimeItem extends ResourceWrapper implements Comparable<TimeItem>  {
		Timeline parent=null;
		double top_y = 0;
		
		TimeItem(final Resource rsrc) {
			super(rsrc);
		}
		
		public abstract MyDate getBeginDate();
		public abstract MyDate getEndDate() ;
		public double getX() {
			return TimeLineMaker.this.toPixelBegin(getBeginDate().beginPadding());
			}
		public double getWidth() {
			double x2= TimeLineMaker.this.toPixelEnd(getEndDate().endPadding());
			return x2-getX();
			}
		public double getY() {
			return this.top_y;
			}
		public double getMaxX() {
			return getX()+getWidth();
			}
		public double getMaxY() {
			return getY()+getHeight();
			}
		public abstract double getHeight();
		
		@Override
		public int compareTo(TimeItem o) {
			int i = getBeginDate().compareTo(o.getBeginDate());
			if(i!=0) return i;
			return getEndDate().compareTo(o.getEndDate());
			}
		
		abstract void writeSVG(XMLStreamWriter w) throws XMLStreamException;
		
		@Override
		public String toString() {
			return String.valueOf(getBeginDate())+" -> "+String.valueOf(getEndDate());
			}

		}
	
	private class Event extends TimeItem {
		protected MyDate beginDate = null;
		protected MyDate endDate = null;
		
		Event(Resource rsrc) {
			super(rsrc);
			}
		
		@Override
		public MyDate getBeginDate() {
			return this.beginDate;
			}
		
		@Override
		public MyDate getEndDate() {
			return this.endDate;
			}
		
		
		
		@Override
		public double getHeight() {
			return 128;
			}
		
		@Override
		void writeSVG(XMLStreamWriter w) throws XMLStreamException {
			w.writeStartElement("g");
			w.writeStartElement("rect");
			w.writeAttribute("x", String.valueOf(getX()));
			w.writeAttribute("y", String.valueOf(getY()));
			w.writeAttribute("width", String.valueOf(getWidth()));
			w.writeAttribute("height", String.valueOf(getHeight()));
			w.writeAttribute("fill", "none");
			w.writeAttribute("stroke", "red");
			
			w.writeEndElement();
			
			w.writeStartElement("foreignObject");
			w.writeAttribute("x", String.valueOf(getX()));
			w.writeAttribute("y", String.valueOf(getY()));
			w.writeAttribute("width", String.valueOf(getWidth()));
			w.writeAttribute("height", String.valueOf(getHeight()));

			w.writeStartElement("div");
			w.writeDefaultNamespace("http://www.w3.org/1999/xhtml");
			w.writeCharacters("todo");
			w.writeEndElement();//div
			w.writeEndElement();//foreignObject
			
			w.writeEndElement();
			}
		}

	private class Timeline  extends TimeItem {
		private List<TimeItem> items = new ArrayList<>();
		
		Timeline(Resource rsrc) {
			super(rsrc);
			}
		
		List<TimeItem> getItems() {
			return items;
			}
		// pileup
		@Override
		public MyDate getBeginDate() {
			return getItems().stream()
				.map(E->E.getBeginDate().beginPadding())
				.reduce((A, B)->Long.compare(A.toDays(), B.toDays())<0?A:B)
				.orElseThrow(()->new IllegalArgumentException("cannot find min start date"));
			}
		@Override
		public MyDate getEndDate() {
			return getItems().stream()
				.map(E->E.getEndDate().endPadding())
				.reduce((A, B)->Long.compare(A.toDays(), B.toDays())<0?B:A)
				.orElseThrow(()->new IllegalArgumentException("cannot find min end date"));
			}
		
		@Override
		public double getY() {
			return this.top_y;
			}
		
		@Override
		public double getX() {
			return getItems().stream().mapToDouble(T->T.getX()).min().getAsDouble();
			}
		@Override
		public double getWidth() {
			return super.getWidth();
			}
		
		@Override
		public double getHeight() {
			return this.top_y+ getItems().stream().mapToDouble(T->T.getHeight()).max().getAsDouble();
			}
		
		void layout() {
			for(TimeItem t:this.items) {
				if(!(t instanceof Timeline)) continue;
				Timeline.class.cast(t).layout( );
				}
			Collections.sort(this.items);
			for(int i=0;i< this.items.size();++i) {
				final TimeItem item_i = this.items.get(i);
				item_i.top_y=MARGIN_SIZE;
				for(;;) {
					boolean ok=true;
					for(int j=0;j<i;++j) {
						final TimeItem item_j = this.items.get(j);
						if(item_j.getMaxX()+MARGIN_SIZE < item_i.getX()) continue;
						if(item_i.getMaxX()+MARGIN_SIZE < item_j.getX()) continue;
						if(item_j.getMaxY()+MARGIN_SIZE < item_i.top_y) continue;
						if(item_i.top_y + item_i.getHeight() < item_j.getY()) continue;
						ok=false;
						break;
						}
					if(ok) break;
					item_i.top_y++;
					}
				}
			}

		@Override
		void writeSVG(final XMLStreamWriter w) throws XMLStreamException {
			w.writeStartElement("g");
			w.writeAttribute("transform", "translate(0,"+this.top_y+")");
			w.writeStartElement("rect");
			w.writeAttribute("x", String.valueOf(getX()));
			w.writeAttribute("y", String.valueOf(getY()));
			w.writeAttribute("width", String.valueOf(getWidth()));
			w.writeAttribute("height", String.valueOf(getHeight()));
			w.writeAttribute("fill", "green");
			w.writeAttribute("stroke", "red");
			w.writeEndElement();//rect
			for(TimeItem item: this.items) {
				item.writeSVG(w);
				}
			w.writeEndElement();
			}
		
		}
	
	
	
	
	
	
	private MyDate  parseDate(Element root) {
		if(XmlUtils.stream(root).anyMatch(N->N.getNodeType()==Node.ELEMENT_NODE))
			{
			MyDate d = new  MyDate();
			for(Node c= root.getFirstChild();c!=null;c=c.getNextSibling()) {
				if(c.getNodeType()!=Node.ELEMENT_NODE) continue;
				Element e= Element.class.cast(c);
				if(e.getNodeName().equals("year")) {
					d.year = Integer.parseInt(e.getTextContent());
					}
				else if(e.getNodeName().equals("month")) {
					d.month = Short.parseShort(e.getTextContent());
					}
				else if(e.getNodeName().equals("day")) {
					d.dayOfMonth = Short.parseShort(e.getTextContent());
					}
				}
			return d.validate();
			}
		else
			{
			String s = root.getTextContent().trim();
			MyDate d = new  MyDate();
			if(s.matches("[0-9]+")) {
				d.year = Integer.parseInt(s);
				return d.validate();
				}
			if(s.matches("[0-9]+[/\\-][0-9]+")) {
				String[] tokens = s.split("[/\\-]");
				if(tokens.length!=2) throw new IllegalArgumentException("bad date "+s);
				d.year = Integer.parseInt(tokens[0]);
				d.month = Short.parseShort(tokens[1]);
				return d.validate();
				}
			if(s.matches("[0-9]+[/\\-][0-9]+[/\\-][0-9]+")) {
				String[] tokens = s.split("[/\\-]");
				if(tokens.length!=3) throw new IllegalArgumentException("bad date "+s);
				d.year = Integer.parseInt(tokens[0]);
				d.month = Short.parseShort(tokens[1]);
				d.dayOfMonth = Short.parseShort(tokens[2]);
				return d.validate();
				}
			}
		throw new IllegalArgumentException("Cannot parse date "+XmlUtils.getNodePath(root));
		}
	
	private Event  parseEvent(Element root) {
		Event evt= new Event(null);
		for(Node c= root.getFirstChild();c!=null;c=c.getNextSibling()) {
			if(c.getNodeType()!=Node.ELEMENT_NODE) continue;
			Element e= Element.class.cast(c);
			if(e.getNodeName().equals("start")) {
				evt.beginDate = parseDate(e);
				}
			else if(e.getNodeName().equals("end")) {
				evt.endDate = parseDate(e);
				}
			else if(e.getNodeName().equals("when")) {
				evt.beginDate = parseDate(e);
				evt.endDate = evt.beginDate;
				}
			}
		if(evt.beginDate==null) throw new IllegalArgumentException("No start in  "+XmlUtils.getNodePath(root));
		if(evt.endDate==null) throw new IllegalArgumentException("No end in  "+XmlUtils.getNodePath(root));
		System.err.println(evt.beginDate);
		System.err.println(evt.endDate);
		return evt;
		}

	private Timeline  parseTimeline(Element root) {
		final Timeline timeline = new Timeline(null);
		

		
		for(Node c= root.getFirstChild();c!=null;c=c.getNextSibling()) {
			if(c.getNodeType()!=Node.ELEMENT_NODE) continue;
			Element e= Element.class.cast(c);
			if(e.getNodeName().equals("timeline")) {
				final Timeline t2 = parseTimeline(e);
				t2.parent = timeline;
				timeline.items.add(t2);
				}
			else if(e.getNodeName().equals("event")) {
				final Event evt =parseEvent(e);
				evt.parent= timeline;
				timeline.items.add(evt);
				}
			}
		if(timeline.items.isEmpty()) throw new IllegalArgumentException("No item in  "+XmlUtils.getNodePath(root));
		System.err.println(timeline.items);
		return timeline;
		}
	
	
	private void collectIds(Element root) {
		for(Node c= root.getFirstChild();c!=null;c=c.getNextSibling()) {
			if(c.getNodeType()!=Node.ELEMENT_NODE) continue;
			final Element E= Element.class.cast(c);
			final Attr att = E.getAttributeNode("id");
			if(att!=null) {
				final String id=att.getValue();
				if(id2node.containsKey(id)) {
					throw new IllegalArgumentException("duplicate id "+id+" "+XmlUtils.getNodePath(E));
					}
				id2node.put(id, E);
				}
			collectIds(E);
			}
		}
	
	@Override
	public int doWork(final List<String> args) {
		try {
			for(String arg:args ) {
				this.model.read(arg);
				}
			if(this.model.isEmpty()) {
				LOG.error("no data");
				return -1;
				}
			

			
		
			
			try(Writer w0=IOUtils.openPathAsWriter(output)) {
				final XMLOutputFactory xof = XMLOutputFactory.newFactory();
				final XMLStreamWriter w=xof.createXMLStreamWriter(w0);
				
				w.writeStartElement("html");
				w.writeStartElement("head");
				
				w.writeEndElement();//head
				w.writeStartElement("body");
				
				w.writeStartElement("svg");
				w.writeDefaultNamespace(SVG.NS);
				w.writeAttribute("width", String.valueOf(main_timeline.getWidth()+1));
				w.writeAttribute("height", String.valueOf(main_timeline.getHeight()+1));
				main_timeline.writeSVG(w);
				w.writeEndElement();//svg
				

				w.writeEndElement();//body

				w.writeEndElement();//html
				w.flush();
				}
			return 0;
			}
		catch(final Exception err) {
			LOG.error(err);
			return -1;
			}
		}
	
	
	public static ProgramDescriptor getProgramDescriptor() {
    	return new ProgramDescriptor() {
    		@Override
    		public String getName() {
    			return "timelinemaker";
    			}
    		};
    	}
	
	
	public static void main(final String[] args) {
		new TimeLineMaker().instanceMainWithExit(args);
		}
	}
