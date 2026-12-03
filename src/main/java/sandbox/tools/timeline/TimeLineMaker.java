package sandbox.tools.timeline;

import java.awt.Color;
import java.io.Writer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;

import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;

import com.beust.jcommander.Parameter;

import sandbox.Launcher;
import sandbox.Logger;
import sandbox.awt.Colors;
import sandbox.io.IOUtils;
import sandbox.jena.JenaUtils;
import sandbox.tools.central.ProgramDescriptor;

public class TimeLineMaker  extends Launcher
	{
	private static final String NS="http://xxx./timeline#";
	//  https://stackoverflow.com/questions/9141871
	private static final Logger LOG = Logger.builder(TimeLineMaker.class).build();
	@Parameter(names={"-o","--output"},description=OUTPUT_OR_STANDOUT)
	private Path output = null;
	private final Model model = ModelFactory.createDefaultModel();
	
	private static final Property PROP_START = ResourceFactory.createProperty(NS, "begin");
	private static final Property PROP_END = ResourceFactory.createProperty(NS, "end");
	private static final Property PROP_WHEN = ResourceFactory.createProperty(NS, "when");
	private static final Resource TYPE_EVENT = ResourceFactory.createResource(NS+ "EVENT");
	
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
			MyDate cp = new MyDate();
			cp.year = this.year;
			cp.month = this.month;
			cp.dayOfMonth = this.dayOfMonth;
			return cp;
			}
		
		MyDate beginPadding() {
			MyDate cp =clone();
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
			return super.toString();
			}
		}
	
	private class NodeWrapper<TYPE extends RDFNode> {
		private final TYPE subject;
		NodeWrapper(TYPE  subject) {
			this.subject=subject;
		 	}
		Model getModel() {
			return 	TimeLineMaker.this.model;
			}
		@Override
		public boolean equals(Object obj) {
			return NodeWrapper.class.cast(obj).subject.equals(this.subject);
			}
		@Override
		public int hashCode() {
			return subject.hashCode();
			}
		@Override
		public String toString() {
			return subject.toString();
			}
		TYPE getNode() {
			return this.subject;
			}
		}
	
	private class ResourceWrapper extends NodeWrapper<Resource> {
		ResourceWrapper(Resource  subject) {
			super(subject);
		 	}
		Resource getSubject() {
			return getNode();
			}
		}

	private class Event extends ResourceWrapper implements Comparable<Event> {
		int row_y = 0;
		private MyDate beginDate = null;
		private MyDate endDate = null;
		Event(final Resource subject) {
			super(subject);
		 	}
		
		MyDate getBeginDate() {
			if(this.beginDate==null)  {
				final Statement stmt= JenaUtils.stream(getModel().listStatements(getSubject(), null,(RDFNode)null))
					.filter(STMT->STMT.getObject().isLiteral() && (STMT.getPredicate().equals(PROP_START) ||  STMT.getPredicate().equals(PROP_START)))
					.findFirst()
					.orElseThrow(()->new IllegalArgumentException("Cannot find "+PROP_START+" or "+PROP_WHEN+" for "+getSubject()));
				this.beginDate = parseDate(stmt.getObject().asLiteral());
				if(this.endDate==null && stmt.getPredicate().equals(PROP_WHEN)) {
					this.endDate=beginDate;
					}
				}
			return this.beginDate;
			}
		
		MyDate getEndDate() {
			if(this.endDate==null)  {
				final Statement stmt= JenaUtils.stream(getModel().listStatements(getSubject(), null,(RDFNode)null))
						.filter(STMT->STMT.getObject().isLiteral() && (STMT.getPredicate().equals(PROP_END) ||  STMT.getPredicate().equals(PROP_START)))
						.findFirst()
						.orElseThrow(()->new IllegalArgumentException("Cannot find "+PROP_END+" or "+PROP_WHEN+" for "+getSubject()));
					this.endDate = parseDate(stmt.getObject().asLiteral());
					if(this.beginDate==null && stmt.getPredicate().equals(PROP_WHEN)) {
						this.beginDate=this.endDate;
						}
				}
			return this.endDate;
			}
		
		boolean withinDistance(final Event o,long days) {
			if(o.getEndDate().endPadding().toDays() + days < this.beginDate.beginPadding().toDays()) return false;
			if(this.getEndDate().endPadding().toDays() + days < o.beginDate.beginPadding().toDays()) return false;
			return true;
			}
		
		@Override
		public int compareTo(Event o) {
			int i = getBeginDate().compareTo(o.getBeginDate());
			if(i!=0) return i;
			return getEndDate().compareTo(o.getEndDate());
			}
		}

	
	
	
	
	
	private MyDate parseDate(Literal lit) {
		String s = lit.getLexicalForm();
		MyDate d = new  MyDate();
		if(s.matches("[0-9]")) {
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
		throw new IllegalArgumentException("bad date "+s);
		}
	
	@Override
	public int doWork(final List<String> args) {
		try {
			final List<Path> paths = IOUtils.unrollPaths(args);
			if(paths.isEmpty()) {
				LOG.error("no input");
				return -1;
				}
			for(Path path: paths) {
				this.model.read(path.toString());
				}
			if(this.model.isEmpty()) {
				LOG.error("no statement");
				return -1;
				}
			//record all subclasses of 'Event' 
			final Set<Resource> eventTypes = JenaUtils.findAllSubClassesOf(
					this.model,
					TYPE_EVENT
					);
			
			final List<Event> all_events = JenaUtils.stream( this.model.listStatements(null,RDF.type,(RDFNode)null) )
					.filter(STMT->STMT.getObject().isResource())
					.filter(STMT->eventTypes.contains(STMT.getObject().asResource()))
					.map(STMT->STMT.getSubject())
					.collect(Collectors.toSet())
					.stream()
					.map(RSRC->new Event(RSRC))
					.sorted()
					.collect(Collectors.toList());
			
			final MyDate start = all_events.stream()
					.map(E->E.getBeginDate().beginPadding())
					.reduce((A, B)->Long.compare(A.toDays(), B.toDays())<0?A:B)
					.orElseThrow(()->new IllegalArgumentException("cannot find min start date"));

			final MyDate end = all_events.stream()
					.map(E->E.getEndDate().endPadding())
					.reduce((A, B)->Long.compare(A.toDays(), B.toDays())<0?B:A)
					.orElseThrow(()->new IllegalArgumentException("cannot find min end date"));

			final double width = 1000;
			ToIntFunction<MyDate> toPixel = DATE->(int)(((DATE.toDays()-start.toDays())/(double)(end.toDays()-start.toDays()))*width);
			final int row_height= 100;
			
			// pileup
			final List<List<Event>> rows = new ArrayList<>(); 
			for(Event evt: all_events) {
				int y=0;
				while(y< rows.size()) {
					final List<Event> row= rows.get(y);
					int x=0;
					for(x=0;x< row.size();++x) {
						if(row.get(x).withinDistance(evt, 1L)) {
							break;
							}
						}
					if(x==row.size()) {
						row.add(evt);
						evt.row_y = y;
						break;
						}
					y++;
					}
				if(y==rows.size()) {
					final List<Event> row= new ArrayList<>();
					rows.add(row);
					evt.row_y = y;
					row.add(evt);
					}
				}
			try(Writer w0=IOUtils.openPathAsWriter(output)) {
				XMLOutputFactory xof = XMLOutputFactory.newFactory();
				XMLStreamWriter w=xof.createXMLStreamWriter(w0);
				
				w.writeDTD("html");
				w.writeStartElement("html");
				w.writeStartElement("head");
				
				w.writeEndElement();//head
				w.writeStartElement("body");
				w.writeStartElement("div");
				w.writeAttribute("style","position:relative;");
				
				w.writeStartElement("svg");
				w.writeAttribute("width", String.valueOf(width));
				w.writeAttribute("height", String.valueOf(rows.size()*row_height));
				
				w.writeEndElement();
				
				for(Event evt: all_events) {
					int x0 = toPixel.applyAsInt(evt.getBeginDate().beginPadding());
					int x1 = toPixel.applyAsInt(evt.getEndDate().endPadding());
					w.writeStartElement("div");
					HashMap<String, String> styleMap = new HashMap<>();
					styleMap.put("position", "absolute");
					styleMap.put("top", String.valueOf(row_height*evt.row_y));
					styleMap.put("left", String.valueOf(x0)+"px");
					styleMap.put("width",String.valueOf(x1-x0)+"px");
					styleMap.put("height", String.valueOf(evt.row_y));
					float f= (float)Math.random();
					styleMap.put("background-color", Colors.toRGB(new Color(f,f,f)));
					
					
					w.writeAttribute("style",
							styleMap.entrySet().stream().map(KV->KV.getKey()+":"+KV.getValue()+";").collect(Collectors.joining())
							);
					w.writeCharacters(evt.toString());
					w.writeEndElement();//body
					}
				
				w.writeEndElement();//body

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
