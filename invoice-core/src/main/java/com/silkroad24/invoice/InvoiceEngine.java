package com.silkroad24.invoice;

import java.nio.file.Path;
import java.util.function.Consumer;

/** Stable API: no dependency on Swing, Spring, HTTP or storage of web jobs. */
public final class InvoiceEngine {
    public static final class Preview {
        private final String seller;
        private final String number;
        private final String serviceDate;
        private final String gross;
        public Preview(String seller, String number, String serviceDate, String gross) {
            this.seller = seller;
            this.number = number;
            this.serviceDate = serviceDate;
            this.gross = gross;
        }
        public String seller() { return seller; }
        public String number() { return number; }
        public String serviceDate() { return serviceDate; }
        public String gross() { return gross; }
    }
    public Preview inspect(Path file, String confirmedDate) throws Exception {
        var invoice = Invoice.from(ExcelTemplate.readCells(file), confirmedDate);
        return new Preview(invoice.get("E3"), invoice.get("B14"), invoice.service().format(Invoice.DATE), invoice.gross().toPlainString());
    }
    public Path generate(Path root, Path source, String confirmedDate, String office, Consumer<String> progress) throws Exception {
        return new Processor(root, office).generate(source, confirmedDate, progress);
    }
}
