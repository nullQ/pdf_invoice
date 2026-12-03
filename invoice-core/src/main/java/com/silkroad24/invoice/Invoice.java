package com.silkroad24.invoice;
import java.math.*;
import java.text.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;

final class Invoice {
    private final Map<String,String> cells;
    private final LocalDate issue;
    private final LocalDate service;
    private final String sellerZip;
    private final String sellerCity;
    private final String buyerZip;
    private final String buyerCity;
    private final String vatId;
    private final String iban;
    private final String bic;
    private final BigDecimal quantity;
    private final BigDecimal price;
    private final BigDecimal net;
    private final BigDecimal rate;
    private final BigDecimal tax;
    private final BigDecimal gross;
    private final boolean taxFormatRepaired;
    public Invoice(Map<String,String> cells, LocalDate issue, LocalDate service, String sellerZip, String sellerCity, String buyerZip, String buyerCity, String vatId, String iban, String bic, BigDecimal quantity, BigDecimal price, BigDecimal net, BigDecimal rate, BigDecimal tax, BigDecimal gross, boolean taxFormatRepaired) {
        this.cells = cells;
        this.issue = issue;
        this.service = service;
        this.sellerZip = sellerZip;
        this.sellerCity = sellerCity;
        this.buyerZip = buyerZip;
        this.buyerCity = buyerCity;
        this.vatId = vatId;
        this.iban = iban;
        this.bic = bic;
        this.quantity = quantity;
        this.price = price;
        this.net = net;
        this.rate = rate;
        this.tax = tax;
        this.gross = gross;
        this.taxFormatRepaired = taxFormatRepaired;
    }
    public Map<String,String> cells() { return cells; }
    public LocalDate issue() { return issue; }
    public LocalDate service() { return service; }
    public String sellerZip() { return sellerZip; }
    public String sellerCity() { return sellerCity; }
    public String buyerZip() { return buyerZip; }
    public String buyerCity() { return buyerCity; }
    public String vatId() { return vatId; }
    public String iban() { return iban; }
    public String bic() { return bic; }
    public BigDecimal quantity() { return quantity; }
    public BigDecimal price() { return price; }
    public BigDecimal net() { return net; }
    public BigDecimal rate() { return rate; }
    public BigDecimal tax() { return tax; }
    public BigDecimal gross() { return gross; }
    public boolean taxFormatRepaired() { return taxFormatRepaired; }

    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);
    static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    static String req(Map<String,String> c,String key){String s=c.getOrDefault(key,"");require(!s.isBlank(),"Missing required cell: "+key);return s;}
    static String find(String s,String regex){var m=Pattern.compile(regex).matcher(s);require(m.find(),"Invalid field: "+s);return m.group(1).trim();}
    static BigDecimal money(String s){s=s.replace("€", "").strip();require(s.matches("(?:\\d+|\\d{1,3}(?:\\.\\d{3})+)(?:,\\d+)?"),"Invalid German amount: "+s);return new BigDecimal(s.replace(".","").replace(',','.'));}
    static BigDecimal round(BigDecimal x){return x.setScale(2,RoundingMode.HALF_UP);}
    static String de(BigDecimal x){var f=new DecimalFormat("#,##0.00",DecimalFormatSymbols.getInstance(Locale.GERMANY));f.setRoundingMode(RoundingMode.UNNECESSARY);return f.format(x);}
    static String norm(String x){return x.replace('\u00a0',' ').replaceAll("\\s+"," ").strip();}
    static LocalDate date(String s){try{return LocalDate.parse(s,DATE);}catch(DateTimeException e){throw new IllegalArgumentException("Date must be dd.MM.yyyy: "+s);}}
    String get(String key){return cells.getOrDefault(key,"");}
    static Invoice from(Map<String,String> raw,String confirmedService){
        var c=new TreeMap<>(raw);
        for(String key:List.of("A4","A6","A7","A8","A9","A12","B14","E3","E4","E5","F12","A21","B21","C21","D21","E21","F21","G21","G23","E24","G24","G25","B28","A40","A41"))req(c,key);
        require(c.get("A12").equals("Rechnung – Servicegebühr")&&c.get("E3").equals("Silkroad24 GmbH")&&c.get("A9").equals("Deutschland"),"Only Silkroad24 German domestic service invoices are supported");
        require(c.get("A4").equals(c.get("E3")+" | "+c.get("E4")+" | "+c.get("E5")),"Seller address header differs");
        require(c.get("A40").startsWith(c.get("E3")+" ·"),"Bank footer company differs");
        require(c.get("E21").equals("Stk."),"Unsupported unit (only Stk. / H87)");
        require(c.get("B28").equals("Zahlungsbedingungen: 30 Tage ohne Abzug"),"Unsupported payment terms; review template");
        String s=c.getOrDefault("B18","");if(s.isBlank())s=Objects.requireNonNullElse(confirmedService,"");
        require(!s.isBlank(),"Leistungsdatum (B18) required; confirm the actual service date");
        if(confirmedService!=null&&!confirmedService.isBlank()&&!c.getOrDefault("B18","").isBlank())require(date(s).equals(date(confirmedService)),"Confirmed date differs from B18");
        LocalDate issue=date(c.get("F12")), service=date(s);require(!service.isAfter(issue),"Advance payments are not supported");
        c.put("A18","Leistungsdatum:");c.put("B18",service.format(DATE));
        String sz=find(c.get("E5"),"^(\\d{5})\\s+"), sc=find(c.get("E5"),"^\\d{5}\\s+(.+)$"), bz=find(c.get("A8"),"^(\\d{5})\\s+"), bc=find(c.get("A8"),"^\\d{5}\\s+(.+)$");
        String vat=find(c.get("A41"),"Umsatzsteuer ID-Nr\\.\\s*(DE\\d{9})\\b"), iban=find(c.get("A40"),"IBAN\\s*(DE[0-9 ]{20,30})").replace(" ",""),bic=find(c.get("A40"),"BIC/SWIFT\\s*([A-Z0-9]{8}(?:[A-Z0-9]{3})?)\\b");
        require(iban.matches("DE\\d{20}")&&new BigInteger(iban.substring(4)+"1314"+iban.substring(2,4)).mod(BigInteger.valueOf(97)).intValue()==1,"IBAN checksum failed");
        BigDecimal qty=money(c.get("D21")),price=money(c.get("F21")),net=money(c.get("G23")),gross=money(c.get("G25"));
        require(qty.signum()>0&&price.signum()>0&&qty.stripTrailingZeros().scale()<=2&&price.stripTrailingZeros().scale()<=2,"Positive quantity/price with max two decimals required");
        require(net.compareTo(round(qty.multiply(price)))==0&&net.compareTo(money(c.get("G21")))==0,"Line or net total mismatch");
        var rate=money(find(c.get("E24"),"^([\\d,]+)%\\s+USt\\. auf "));
        require(rate.compareTo(new BigDecimal("19"))==0||rate.compareTo(new BigDecimal("7"))==0,"Only standard 19% or 7% VAT supported");
        require(money(find(c.get("E24"),"auf (.+)$")).compareTo(net)==0,"VAT base printed in E24 differs");
        BigDecimal tax=round(net.multiply(rate).movePointLeft(2));boolean repaired=false;
        try{require(money(c.get("G24")).compareTo(tax)==0,"VAT total mismatch");}catch(IllegalArgumentException ex){String src=c.get("G24").replace("€","").strip();require(src.equals(de(tax).replace(',','.'))&&!src.equals(de(tax)),"Invalid or inconsistent VAT total: "+c.get("G24"));repaired=true;}
        require(gross.compareTo(net.add(tax))==0,"Gross total mismatch");
        c.put("G24","€ "+de(tax));
        return new Invoice(Map.copyOf(c),issue,service,sz,sc,bz,bc,vat,iban,bic,qty,price,round(net),rate,tax,round(gross),repaired);
    }
}
