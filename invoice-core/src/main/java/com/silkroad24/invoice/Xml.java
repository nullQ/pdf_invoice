package com.silkroad24.invoice;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

final class Xml {
    static Document parse(byte[] bytes) throws Exception {
        var f=DocumentBuilderFactory.newDefaultInstance(); f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        f.setExpandEntityReferences(false); f.setXIncludeAware(false);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }
    static Document create() throws Exception {return DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument();}
    static byte[] bytes(Document d) throws Exception {
        var f=TransformerFactory.newDefaultInstance(); f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); f.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        var t=f.newTransformer(); t.setOutputProperty(OutputKeys.ENCODING,"UTF-8"); t.setOutputProperty(OutputKeys.INDENT,"no");
        var out=new ByteArrayOutputStream(); t.transform(new DOMSource(d),new StreamResult(out)); return out.toByteArray();
    }
    static List<Element> children(Node n){var result=new ArrayList<Element>(); for(Node c=n.getFirstChild();c!=null;c=c.getNextSibling())if(c instanceof Element)result.add((Element)c); return result;}
    static Element child(Node n,String name){if(n==null)return null;return children(n).stream().filter(e->name.equals(e.getLocalName())||name.equals(e.getTagName())).findFirst().orElse(null);}
    static List<Element> all(Element n,String ns,String name){var l=n.getElementsByTagNameNS(ns,name);var r=new ArrayList<Element>(); for(int j=0;j<l.getLength();j++)r.add((Element)l.item(j)); return r;}
    static String text(Element e){return e==null?"":e.getTextContent();}
    static Element add(Node parent,String ns,String name,String text){Document d=parent instanceof Document?(Document)parent:parent.getOwnerDocument();var e=d.createElementNS(ns,name);parent.appendChild(e);if(text!=null)e.setTextContent(text);return e;}
}
