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
package sandbox.reddit;

//import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
//import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import sandbox.Logger;
import sandbox.date.DateParser;
import sandbox.feed.Atom;
import sandbox.io.IOUtils;
import sandbox.lang.StringUtils;
import sandbox.xml.LenientXmlParser;



public class RedditToAtom {
	private static final Logger LOG=Logger.builder(RedditToAtom.class).build();

	private Document document = null;
	private Element atomRoot = null;
	private Element titleElement=null;
	private final XPath xpath=  XPathFactory.newInstance().newXPath();
	private boolean debug_flag= false;
	

	private void reset() {
		this.document=null;
		this.atomRoot = null;
		this.titleElement=null;
		}
	private Element element(final String s) {
		return this.document.createElementNS(Atom.NS, s);
	}
	private Text text(final String s) {
		return this.document.createTextNode(s);
	}
	private String sanitize(String url) {
		if(url.endsWith(".rss")) {
			url = url.substring(0,url.length()-4);
			}
		if(url.endsWith("/new")) {
			url=url+"/";
			}
		if(!url.contains("?")) {
			url=url+"?feedViewType=compactView&screen_view_count=1&ext-referrer=DIRECT";
			}
		return url;
		}
	private void debugNode(String msg,Node n) {
		if(!debug_flag) return;
		try {
			System.err.println();
			System.err.println("## MSG");
			System.err.println(msg);
			if(n!=null) {
				final Transformer tr=TransformerFactory.newInstance().newTransformer();
				tr.setOutputProperty(OutputKeys.INDENT,"yes");
				tr.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION,"yes");
				System.err.println("## DOM");
				tr.transform(new DOMSource(n), new StreamResult(System.err));
				System.err.println();
				}
			else
				{
				System.err.println("## DOM : null");
				}
			}
		catch(Throwable err) {
			err.printStackTrace();
			}
		}
	
	private boolean isEntry(final Element root) {
		if(!root.getNodeName().equalsIgnoreCase("article")) {
			return false;
			}
		System.err.println("######################################### OK ?"+root);
		if(!root.hasAttribute("data-post-id")) return false;
		return true;
		}
	
	public void setDebug(boolean debug_flag) {
		this.debug_flag = debug_flag;
		}
	
	private Element toEntry(final Element root) throws XPathExpressionException {
		debugNode("scanning entry",root);
		
		final Element shreddit_post =(Element)this.xpath.evaluate( ".//shreddit-post",root,XPathConstants.NODE);
		if(shreddit_post==null) return null;
		
		
		final Element entry = element("entry");
		
			{
			
			
			
			String post_title = shreddit_post.getAttribute("post-title");
			Element title=element("title");
			title.appendChild(text(post_title));
			entry.appendChild(title);
			
			final String permalink= shreddit_post.getAttribute("permalink");
			if(StringUtils.isBlank(permalink)) return null;
			
			Element link=element("link");
			link.setAttribute("href","https://www.reddit.com"+permalink);
			entry.appendChild(link);
			
			String content_href =   shreddit_post.getAttribute("content-href");
			
			if(content_href.toLowerCase().matches(".*\\.(jpg|png|jpeg)") ) {
				Element content = element("content");
				content.setAttribute("type","html");
				Element img = this.document.createElement("img");
				img.setAttribute("src", content_href);
				content.appendChild(img);
				entry.appendChild(content);
				
				Element thumbnail = element("thumbnail");
				thumbnail.setAttribute("url", content_href);
				entry.appendChild(thumbnail);
				
				}
			}
		Attr att =shreddit_post.getAttributeNode("created-timestamp");
		if(att!=null) {
			try
			{
				final DateParser dateParser=new  DateParser();
				
				//Instant t=Instant.ofEpochMilli(Long.parseLong(att.getValue()));
				final Date date=dateParser.apply(att.getValue()).orElse(null);
				if(date!=null) {
					Element e = element("published");
					entry.appendChild(e);
					e.appendChild(text(att.getValue()));
					e = element("updated");
					entry.appendChild(e);
					e.appendChild(text(att.getValue()));
					}
				else
					{
					LOG.error("cannot parse date "+att.getValue()+".");
					}
				}
			catch(Throwable err) {
				LOG.error(err);
				}
			}
		 att =root.getAttributeNode("data-post-id");
		if(att!=null) {
			Element e = element("id");
			entry.appendChild(e);
			e.appendChild(text(att.getValue()));
			}
		att=shreddit_post.getAttributeNode("author");
		if(att!=null) {
			Element e = element("author");
			entry.appendChild(e);
			Element e2 = element("name");
			e.appendChild(e2);
			e2.appendChild(text(att.getValue()));
			}
		
		debugNode("entry is", entry);	
		
		
		return entry;
		}
	private void scan(final Element root)  throws Exception {
		if(this.titleElement==null) {
			final String t=(String)this.xpath.evaluate(".//shreddit-subreddit-header-buttons/@name", root, XPathConstants.STRING);
			if(t!=null) {
				this.titleElement= element("title");
				this.atomRoot.appendChild(this.titleElement);
				this.titleElement.appendChild(text(t));
			}
		}
		

		
		for(Node n=root.getFirstChild();n!=null;n=n.getNextSibling()) {
			if(n.getNodeType()!=Node.ELEMENT_NODE) continue;
			final Element e =Element.class.cast(n);
			if(isEntry(e)) {
				final Element E = toEntry(e);
				if(E!=null) this.atomRoot.appendChild(E);
				}
			scan(e);	
			}
		}
	
	private Optional<Document> parseHtmlString(final String html,final String url1) throws Exception {
		final DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		this.document = dbf.newDocumentBuilder().newDocument();
		this.atomRoot = element("feed");
		this.document.appendChild(this.atomRoot);
		Element id= element("id");
		this.atomRoot.appendChild(id);
		id.appendChild(text(StringUtils.md5(url1)));
		
		final LenientXmlParser xmllenient=new LenientXmlParser();
		xmllenient.setDebug(this.debug_flag);
		final DocumentFragment frag = xmllenient.parse(new StringReader(html));
		
				
		for(Node c=frag.getFirstChild();c!=null;c=c.getNextSibling()) {
			if(c.getNodeType()!=Node.ELEMENT_NODE) continue;
			scan(Element.class.cast(c));
			}
			
		
		
		
		if(this.titleElement==null) {
			this.titleElement= element("title");
			this.atomRoot.appendChild(this.titleElement);
			this.titleElement.appendChild(text(url1));
			}
		
		debugNode("At the end ",this.document);
		final Optional<Document> ret  = Optional.of(this.document);
		debugNode("ret ",ret.orElse(null));
		reset();
		return ret;
		}
	
	public Optional<Document> fetch(final CloseableHttpClient client, final String url) throws IOException {
		reset();
		final String url1 = sanitize(url);
		try(CloseableHttpResponse resp=client.execute(new HttpGet(url1))) {
		if(resp.getStatusLine().getStatusCode()!=200) {
			LOG.error("cannot fetch "+url1+" "+resp.getStatusLine());
			return Optional.empty();
			}
		
		//DocumentBuilder documentBuilder = dbf.newDocumentBuilder();
		final String html;
		try(ByteArrayOutputStream baos =new ByteArrayOutputStream() ) {
			resp.getEntity().writeTo(baos);
			html=new String(baos.toByteArray());
			if(this.debug_flag) {
				System.err.println(url1);
				System.err.println(html);
				System.err.println();
				}
			
			
			final Optional<Document> ret  = parseHtmlString(html, url1);
			reset();
			if(ret.isPresent()) {
				debugNode("Returning1",ret.get());
				}
			else
				{
				debugNode("Nothing to return",null);
				}
			
			return ret;
			}
		catch(final Throwable err) {
			LOG.error(err);
			return Optional.empty();
			}
		}
	
//		final TidyToDom htmlTidy = new TidyToDom();//
	//htmlTidy.importString(html);
	//return Optional.empty();
		}
	
public static boolean isRedditURL(final String url) {
	return url.startsWith("https://www.reddit.com/");
	}
public static void main(String[] args) throws Exception {
	try(Reader r=args.length==0?new InputStreamReader(System.in, "UTF-8"):new FileReader(args[0])) {
		final String html=IOUtils.slurp(r);
		final RedditToAtom r2a = new RedditToAtom();
		r2a.setDebug(true);
		Optional<Document> dom = r2a.parseHtmlString(html,args.length==0?"stdin":args[0]);
		if(!dom.isPresent()) {
			LOG.error("cannot parse input.");
			}
		else
			{
			final Transformer tr=TransformerFactory.newInstance().newTransformer();
			tr.setOutputProperty(OutputKeys.INDENT,"yes");
			tr.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION,"yes");
			tr.transform(new DOMSource(dom.get()), new StreamResult(System.out));
			}
		}
	}
}
