/*
The MIT License (MIT)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

*/
package sandbox.xml;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import sandbox.io.Lexer;

public class LenientXmlParser {
	private boolean debug_flag=false;
	public  DocumentFragment parse(Reader r) throws IOException {
		Document dom;
		try {
			dom = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument();
		} catch (ParserConfigurationException e) {
			throw new IOException(e);
			}
		return parse(dom,r);
		}
	public void setDebug(boolean b) {
		this.debug_flag=b;
	}
	
	public  DocumentFragment parse(Document owner,Reader r) throws IOException {
		DocumentFragment frag=owner.createDocumentFragment();
		try(Lexer lex=new Lexer(r)) {
			parse(lex,frag);
			debug("merge text",null);
			mergeText(frag);
			}
		return frag;
		}
	
	private void mergeText(Node root) {
		if(!root.hasChildNodes()) return;
		
		Node c1=root.getFirstChild();
		for(;;) {
			Node c2 = c1.getNextSibling();
			if(c2==null) break;
			if(c1 instanceof Text && c2 instanceof Text) {
				Node c3= root.getOwnerDocument().createTextNode(
						Text.class.cast(c1).getData()+
						Text.class.cast(c2).getData()
						);
				root.removeChild(c2);
				root.replaceChild(c3, c1);
				c1=c3;
				}
			else
				{
				c1=c2;
				}
			}
		for(Node c=root.getFirstChild();c!=null;c=c.getNextSibling()) {
			mergeText(c);
			}
	}
	
	
	private boolean isXmlStartNameChar(int c) {
		if(c==Lexer.EOF) return false;
		return Character.isLetter(c) || c=='_';
		}
	private boolean isXmlNameChar(int c) {
		if(c==Lexer.EOF) return false;
		return isXmlStartNameChar(c) || Character.isDigit(c) || c=='-' || c=='.' || c==':';
		}
	
	private void debug(final String msg,final Lexer lex) {
		if(!debug_flag) return;
		System.err.println("[DEBUG]"+msg+":"+(lex==null?"":lex.toString()));
		}
	
	private void parse(final Lexer lexer,final Node root)  throws IOException {
		while(!lexer.eof()) {
			debug("loop",lexer);

			if(lexer.downstream("<!--")) {
				debug("comment",lexer);
				comment(lexer,root);
				}
			else if(lexer.downstream("<![CDATA[")) {
				debug("cdata",lexer);
				cdata(lexer,root);
				}
			else if(lexer.downstream("<!DOCTYPE")) {
				debug("doctype",lexer);
				doctype(lexer,root);
				}
			else if(lexer.peek()=='<' && isXmlStartNameChar(lexer.peek(1))) {
				debug("opentag",lexer);
				lexer.consume(1);
				String tag = xmlName(lexer);
				Map<String,String> atts  = parseAttributes(lexer);
				Element E= root.getOwnerDocument().createElement(tag);
				root.appendChild(E);

				for(String key:atts.keySet()) {
					E.setAttribute(key, atts.get(key));
					}
				lexer.skipWithspaces();
				if(lexer.downstream("/>")) {
					lexer.consume(2);
					continue;
					}
				else if(lexer.downstream(">")) {
					lexer.consume(1);
					parse(lexer,E);
					}
				else
					{
					debug("boum xml1",lexer);
					}
				}
			else if(lexer.peek()=='<' && lexer.peek(1)=='/' && isXmlStartNameChar(lexer.peek(2))) {
				debug("close tag",lexer);
				lexer.consume(2);
				String tag = xmlName(lexer);
				debug("close tag <"+tag+">",lexer);
				parseAttributes(lexer);//ignore any att
				lexer.skipWithspaces();
				if(lexer.downstream(">")) {
					lexer.consume(1);
					break;
					}
				else
					{
					debug("boum xml2",lexer);
					}
				}
			else if(lexer.peek()=='<') /* just text */ {
				root.appendChild(root.getOwnerDocument().createTextNode("<"));
				lexer.consume(1);
				}
			else
				{
				text(lexer,root);
				}
			}
		}
	
	private String xmlName(final Lexer lexer) throws IOException {
		int c = lexer.peek();
		if(!isXmlStartNameChar(c)) {
			debug("not xml start char ?? ",lexer);
			return null;
			}
		final StringBuilder sb=new StringBuilder();
		sb.append((char)c);
		lexer.consume(1);
		for(;;) {
			c= lexer.peek();
			if(!isXmlNameChar(c)) break;
			lexer.consume(1);
			sb.append((char)c);
			}
		debug("return xml name "+sb,lexer);
		return sb.toString();
		}
	
	private Map<String,String> parseAttributes(Lexer lexer) throws IOException {
		Map<String,String> att=new LinkedHashMap<>();
		int c;
		while (true) {
			c = lexer.peek();
			if (c == Lexer.EOF|| c == '/'|| c=='>') break;
			if (Character.isWhitespace(c)) {
				lexer.consume(1);
				continue;
				}
			if(!isXmlStartNameChar(c)) {
				lexer.consume(1);
				continue;
				}
			String aname = xmlName(lexer);
			lexer.skipWithspaces();
			c = lexer.peek();
			if(c!='=') {
				att.put(aname, "true");
				}
			else
				{
				lexer.consume(1);
				lexer.skipWithspaces();
				String value= readAttrValue(lexer);
				if(value==null) value="true";
				att.put(aname, value);
				}
		}
		return att;
		}
	private String readAttrValue(final Lexer lexer) throws IOException {
		int first=lexer.peek();
		final StringBuilder sb = new StringBuilder();
		if (first == '"' || first == '\'') {
			final char quote = (char) first;
			lexer.consume(1);
			for(;;) {
				final int c= lexer.peek();
				if(c==Lexer.EOF) {
					break;
					}
				else if (c == quote) {
					lexer.consume(1);
					break;
					}
				else if (c == '&') {
					sb.append(entity(lexer)); 
					}
				else 
					{
					lexer.consume(1);
					sb.append((char) c);
					}
				}
			}
		else
			{
			for(;;) {
				int c= lexer.peek();
				if(c==Lexer.EOF || c=='>' || c=='/' || Character.isWhitespace(c)) {
					break;
					}
				if(c=='&') {
					sb.append(entity(lexer));
					}
				else
					{
					lexer.consume(1);
					sb.append((char)c);
					}
				}
			}
		return sb.toString();
		}
	
	private String entity(final Lexer lexer) throws IOException {
		int c= lexer.peek();
		if(c!='&') return null;
		StringBuilder sb = new StringBuilder("&");
		lexer.consume(1);
		for(;;) {
			c= lexer.peek();
			if(c==Lexer.EOF || c=='<' || c=='>' || c=='/' || Character.isWhitespace(c)) {
				break;
				}
			else
				{
				lexer.consume(1);
				sb.append((char)c);
				if(c==';') break;
				}
			}
		final String s= sb.toString();
		if(s.equalsIgnoreCase("&lt;")) return "<";
		if(s.equalsIgnoreCase("&gt;")) return ">";
		if(s.equalsIgnoreCase("&amp;")) return "&";
		if(s.equalsIgnoreCase("&apos;")) return "\'";
		if(s.equalsIgnoreCase("&quot;")) return "\"";
		if(s.matches("&#[a-fA-F0-9]+;")) {
			//int hexa=Integer.parseInt(s.substring(2, s.length()-1),14);
			//return s+" hexa="+hexa+":"+Character.toString(hexa);
			}
		return s;
		}
	private void text(Lexer lexer,Node parent) throws IOException {
		StringBuilder sb=new  StringBuilder();
		for(;;) {
			int c = lexer.peek();
			if(c=='<' || c==Lexer.EOF) break;
			if(c=='&') {
				sb.append(entity(lexer));
				}
			else
				{
				lexer.consume(1);
				sb.append((char)c);
				}
			}
		if(sb.length()>0) {
			parent.appendChild(parent.getOwnerDocument().createTextNode(sb.toString()));
			}
		}
	private void comment(Lexer lexer,Node parent) throws IOException {
		if(!lexer.downstream("<!--")) return;
		lexer.consume(4);
		StringBuilder sb=new  StringBuilder();
		int c;
		for(;;) {
			c = lexer.peek();
			if( c==Lexer.EOF) break;
			if(lexer.downstream("-->")) {
				lexer.consume(3);
				break;
				}
			lexer.consume(1);
			sb.append((char)c);
			}
		if(sb.length()>0) {
			parent.appendChild(parent.getOwnerDocument().createComment(sb.toString()));
			}
		}
	private void cdata(Lexer lexer,Node parent) throws IOException {
		if(!lexer.downstream("<![CDATA[")) return;
		lexer.consume(9);
		StringBuilder sb=new  StringBuilder();
		int c;
		for(;;) {
			c = lexer.peek();
			if( c==Lexer.EOF) break;
			if(lexer.downstream("]]>")) {
				lexer.consume(3);
				break;
				}
			lexer.consume(1);
			sb.append((char)c);
			}
		if(!isIgnoringEmptyText()|| sb.length()>0) {
			parent.appendChild(parent.getOwnerDocument().createCDATASection(sb.toString()));
			}
		}
	private void doctype(Lexer lexer,Node parent) throws IOException {
		if(!lexer.downstream("<!DOCTYPE")) return;
		lexer.consume(9);
		StringBuilder sb=new  StringBuilder();
		int c;
		for(;;) {
			c = lexer.peek();
			if( c==Lexer.EOF) break;
			if(c=='>') {
				lexer.consume(1);
				break;
				}
			lexer.consume(1);
			sb.append((char)c);
			}
		//ignore doctype
		}
	private boolean isIgnoringEmptyText() {
		return false;
	}
private static void main_dump(DocumentFragment n) throws Exception {
	final Transformer tr=TransformerFactory.newInstance().newTransformer();
	tr.setOutputProperty(OutputKeys.INDENT,"yes");
	tr.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION,"yes");
	for(Node c=n.getFirstChild();c!=null;c=c.getNextSibling()) {
		tr.transform(new DOMSource(c), new StreamResult(System.out));
		}
	}
public static void main(String[] args) throws Exception{
	final LenientXmlParser parser= new LenientXmlParser();
	parser.setDebug(true);
	if(args.length==0) {
		main_dump(parser.parse(new InputStreamReader(System.in)));
		}
	else for(String arg: args) {
		main_dump(parser.parse(Files.newBufferedReader(Paths.get(arg))));
		}
	}
	
}
