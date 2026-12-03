package com.silkroad24.invoice;
import java.nio.file.*;
import java.time.format.DateTimeFormatter;
import org.w3c.dom.*;

/** EN 16931 CII mapping for the narrowly supported invoice model. */
final class CiiXml {
    static final String RSM="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100", RAM="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100", UDT="urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100";
    static Element r(Node p,String n){return Xml.add(p,RAM,"ram:"+n,null);}
    static Element v(Node p,String n,String x){return Xml.add(p,RAM,"ram:"+n,x);}
    static void opt(Node p,String n,String x){if(!x.isBlank())v(p,n,x);}
    static void dt(Node p,String name,java.time.LocalDate date){var e=Xml.add(r(p,name),UDT,"udt:DateTimeString",date.format(DateTimeFormatter.BASIC_ISO_DATE));e.setAttribute("format","102");}
    static void address(Node p,String zip,String street,String city){var a=r(p,"PostalTradeAddress");v(a,"PostcodeCode",zip);v(a,"LineOne",street);v(a,"CityName",city);v(a,"CountryID","DE");}
    static void tax(Node p,Invoice i,boolean header){var t=r(p,"ApplicableTradeTax");if(header)v(t,"CalculatedAmount",i.tax().toPlainString());v(t,"TypeCode","VAT");if(header)v(t,"BasisAmount",i.net().toPlainString());v(t,"CategoryCode","S");v(t,"RateApplicablePercent",i.rate().toPlainString());}
    static byte[] generate(Invoice i)throws Exception{
        var doc=Xml.create();var root=Xml.add(doc,RSM,"rsm:CrossIndustryInvoice",null);root.setAttributeNS("http://www.w3.org/2000/xmlns/","xmlns:rsm",RSM);root.setAttributeNS("http://www.w3.org/2000/xmlns/","xmlns:ram",RAM);root.setAttributeNS("http://www.w3.org/2000/xmlns/","xmlns:udt",UDT);
        var ctx=Xml.add(root,RSM,"rsm:ExchangedDocumentContext",null);v(r(ctx,"GuidelineSpecifiedDocumentContextParameter"),"ID","urn:cen.eu:en16931:2017");
        var d=Xml.add(root,RSM,"rsm:ExchangedDocument",null);v(d,"ID",i.get("B14"));v(d,"TypeCode","380");dt(d,"IssueDateTime",i.issue());v(r(d,"IncludedNote"),"Content",i.get("A41"));
        var tx=Xml.add(root,RSM,"rsm:SupplyChainTradeTransaction",null);var line=r(tx,"IncludedSupplyChainTradeLineItem");v(r(line,"AssociatedDocumentLineDocument"),"LineID",i.get("A21"));var prod=r(line,"SpecifiedTradeProduct");v(prod,"SellerAssignedID",i.get("B21"));v(prod,"Name",Invoice.norm(i.get("C21")));
        var agr=r(line,"SpecifiedLineTradeAgreement");v(r(agr,"NetPriceProductTradePrice"),"ChargeAmount",i.price().toPlainString());var q=v(r(line,"SpecifiedLineTradeDelivery"),"BilledQuantity",i.quantity().toPlainString());q.setAttribute("unitCode","H87");var ls=r(line,"SpecifiedLineTradeSettlement");tax(ls,i,false);v(r(ls,"SpecifiedTradeSettlementLineMonetarySummation"),"LineTotalAmount",i.net().toPlainString());
        var ha=r(tx,"ApplicableHeaderTradeAgreement");var seller=r(ha,"SellerTradeParty");v(seller,"Name",i.get("E3"));if(!i.get("F13").isBlank()||!i.get("F14").isBlank()||!i.get("F15").isBlank()){var c=r(seller,"DefinedTradeContact");opt(c,"PersonName",i.get("F13"));if(!i.get("F14").isBlank())v(r(c,"TelephoneUniversalCommunication"),"CompleteNumber",i.get("F14"));if(!i.get("F15").isBlank())v(r(c,"EmailURIUniversalCommunication"),"URIID",i.get("F15"));}address(seller,i.sellerZip(),i.get("E4"),i.sellerCity());if(!i.get("E8").isBlank())v(r(seller,"URIUniversalCommunication"),"URIID",i.get("E8")).setAttribute("schemeID","EM");v(r(seller,"SpecifiedTaxRegistration"),"ID",i.vatId()).setAttribute("schemeID","VA");
        var buyer=r(ha,"BuyerTradeParty");opt(buyer,"ID",i.get("B16"));v(buyer,"Name",i.get("A6"));address(buyer,i.buyerZip(),i.get("A7"),i.buyerCity());if(!i.get("B15").isBlank())v(r(ha,"SellerOrderReferencedDocument"),"IssuerAssignedID",i.get("B15"));if(!i.get("B17").isBlank())v(r(ha,"BuyerOrderReferencedDocument"),"IssuerAssignedID",i.get("B17"));
        dt(r(r(tx,"ApplicableHeaderTradeDelivery"),"ActualDeliverySupplyChainEvent"),"OccurrenceDateTime",i.service());var hs=r(tx,"ApplicableHeaderTradeSettlement");v(hs,"InvoiceCurrencyCode","EUR");var pay=r(hs,"SpecifiedTradeSettlementPaymentMeans");v(pay,"TypeCode","58");v(r(pay,"PayeePartyCreditorFinancialAccount"),"IBANID",i.iban());v(r(pay,"PayeeSpecifiedCreditorFinancialInstitution"),"BICID",i.bic());tax(hs,i,true);v(r(hs,"SpecifiedTradePaymentTerms"),"Description",i.get("B28"));
        var sum=r(hs,"SpecifiedTradeSettlementHeaderMonetarySummation");v(sum,"LineTotalAmount",i.net().toPlainString());v(sum,"ChargeTotalAmount","0.00");v(sum,"AllowanceTotalAmount","0.00");v(sum,"TaxBasisTotalAmount",i.net().toPlainString());v(sum,"TaxTotalAmount",i.tax().toPlainString()).setAttribute("currencyID","EUR");v(sum,"GrandTotalAmount",i.gross().toPlainString());v(sum,"TotalPrepaidAmount","0.00");v(sum,"DuePayableAmount",i.gross().toPlainString());return Xml.bytes(doc);
    }
}
