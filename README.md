# pdf_invoice – E-Rechnungsservice V3.0.2

[Chinesische Dokumentation / 中文说明](README.zh-CN.md)

Java-basierter Dienst zur Erstellung und technischen Prüfung elektronischer Rechnungen aus der bestehenden Excel-Vorlage von Silkroad24. Die Anwendung kann lokal im Browser, auf einem internen Server oder als Docker-Container betrieben werden. Über eine REST-API können bestehende WinForms- und ERP-Anwendungen angebunden werden.

**Zielformat:** ZUGFeRD / Factur-X, Profil EN 16931, PDF/A-3b mit eingebetteter `factur-x.xml`.

> Entwicklungsstand: Quellcode und Bereitstellungsskripte liegen vor. Der Java-Kern ohne externe Bibliotheken und der LibreOffice-Export wurden getestet. Der vollständige Maven-Build, die Integration von Mustang/PDFBox, die abschließende Normprüfung und der Betrieb unter Windows/Docker sind noch nicht vollständig verifiziert. Keine produktive Freigabe ohne Abnahmetests.

## 1. Funktionsumfang und Architektur

- `invoice-core`: Excel-Import (OOXML), Datenmodell, Betragsprüfung mit BigDecimal, CII-XML, LibreOffice-Konvertierung, Mustang-Integration und PDF/XML-Abgleich.
- `invoice-web`: Spring Boot, Spring Security, REST-Schnittstellen, Browseroberfläche (HTML/CSS/JavaScript), Auftragsverwaltung und dateibasierte Speicherung.
- Auswahl lokaler XLSX-Dateien oder vorhandener Dateien im serverseitigen Verzeichnis `data/xlsx/`; mehrere Dateien werden nacheinander verarbeitet (maximal 30 pro Browser-Stapel).
- Originaldateien bleiben unverändert. Je Auftrag wird ein isoliertes Arbeitsverzeichnis angelegt. Nur bei bestandenen konfigurierten Prüfungen wird das PDF zum Download freigegeben.
- Persistente Prüfung auf doppelte Rechnungsnummern anhand des Rechnungsausstellers und der Rechnungsnummer; keine automatische Überschreibung freigegebener Rechnungen.

Der aktuelle Stand unterstützt die feste Vorlage `Sheet4` mit einer Position, Silkroad24 GmbH, inländische steuerpflichtige Dienstleistungen, EUR, 19 % bzw. 7 % Umsatzsteuer, Einheit Stk. und 30 Tage Zahlungsfrist. Mehrere Positionen, Formeln, Steuerbefreiungen, Reverse Charge, Gutschriften und Vorauszahlungen werden nicht unterstützt. Das tatsächliche Leistungsdatum ist durch die Buchhaltung zu bestätigen.

## 2. Voraussetzungen

| Komponente | Version / Zweck |
| --- | --- |
| Java | JDK 21 LTS |
| Maven | 3.9.x |
| Spring Boot | 4.0.10 |
| Mustangproject | 2.26.0 |
| Apache PDFBox | 3.0.8 |
| LibreOffice | Calc / Headless; getestete Version 25.2.3.2 |
| Datenbank | Nicht erforderlich |

## 3. Lokale Installation unter Windows

JDK 21, Maven und LibreOffice installieren. Maven muss tatsächlich unter Java 21 laufen; Java 8 ist nicht kompatibel. In PowerShell im Projektverzeichnis:

```powershell
$env:PDF_INVOICE_JAVA_HOME = 'C:\Pfad\zum\jdk-21'
$env:JAVA_HOME = $env:PDF_INVOICE_JAVA_HOME
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
mvn -version
.\build.bat
```

Der erste Build benötigt Internetzugang zu den Maven-Repositories. Bei Erfolg entsteht `invoice-web/target/pdf_invoice.jar`. `java-env.bat` enthält eine installationsspezifische Vorgabe, die mit `PDF_INVOICE_JAVA_HOME` überschrieben wird. Andere Java-Projekte müssen nicht umgestellt werden.

```powershell
$env:LIBREOFFICE_PATH = 'C:\Program Files\LibreOffice\program\soffice.com'
$env:INVOICE_USER = 'invoice'
# INVOICE_PASSWORD vor dem Start sicher als Umgebungsvariable setzen.
.\start.bat
```

Browser: http://127.0.0.1:8080. Standardbenutzer: `invoice`. Ohne festgelegtes Kennwort gibt Spring Boot ein temporäres Entwicklungskennwort im Startprotokoll aus. Beim direkten Start der JAR-Datei `SPRING_SECURITY_USER_PASSWORD` verwenden. Kennwörter niemals in Git einchecken.

## 4. Bedienung und Prüfablauf

1. XLSX-Datei auswählen. Bei einer Einzelrechnung kann ein fehlendes Leistungsdatum über die Oberfläche ergänzt werden; bei Stapelverarbeitung muss B18 je Datei ausgefüllt sein.
2. Pflichtfelder, Datum und Beträge prüfen; CII-XML aus demselben Datenstand erzeugen.
3. Temporäre Excel-Kopie für den Druck vorbereiten und über LibreOffice als PDF/A-3b exportieren.
4. PDF-Inhalte mit den Rechnungsdaten abgleichen. Mustang bettet `factur-x.xml` ein; anschließend folgen technische Validierung und erneuter Abgleich.
5. Freigegebenes PDF mit unverändertem Dateibasisnamen herunterladen. Bei Fehlern wird die Ausgabe gesperrt.

`APPROVED` bedeutet lediglich, dass die konfigurierten technischen Prüfungen bestanden wurden. Eine steuerliche oder buchhalterische Freigabe wird dadurch nicht ersetzt.

## 5. Projekt- und Datenstruktur

```text
pdf_invoice/
  pom.xml
  invoice-core/
  invoice-web/
  deploy/
  tests/
  build.bat / start.bat / java-env.bat
  build.sh / start.sh
  Dockerfile / compose.yaml
  data/                          # nur lokal, nicht in Git
    xlsx/
    jobs/<UUID>/
      xlsx/<Originalname>.xlsx
      pdf/<Originalname>.pdf
      logs/run-*/
      progress.log
      job.properties
    registry/<SHA256>.txt
```

Die PDF-Datei hat denselben Basisnamen wie die XLSX-Datei. Sie liegt im jeweiligen Auftragsverzeichnis, nicht in einem gemeinsamen flachen PDF-Ordner. `data/` und `sample/` enthalten ggf. vertrauliche Rechnungsdaten und gehören nicht in das Repository. Auch Prüfprotokolle und Testdateien vor dem Commit auf personenbezogene Daten, Kontodaten und Geschäftsgeheimnisse prüfen. Für einen Checkout ohne Rechnungsdaten `data/xlsx/` und `data/jobs/` lokal anlegen und eine freigegebene Vorlage bereitstellen.

## 6. REST-API

| Methode | Pfad | Funktion |
| --- | --- | --- |
| GET | `/api/csrf` | CSRF-Token und Headername abrufen |
| GET | `/api/files` | Serverdateien auflisten |
| POST | `/api/invoices/generate` | XLSX hochladen (`file`, optional `serviceDate`) |
| POST | `/api/invoices/local` | Serverdatei verarbeiten (`filename`, optional `serviceDate`) |
| GET | `/api/jobs` | Letzte 100 Aufträge |
| GET | `/api/jobs/{id}` | Auftragsstatus |
| GET | `/api/invoices/{id}/pdf` | PDF herunterladen |
| GET | `/api/invoices/{id}/xml` | XML herunterladen |
| GET | `/api/invoices/{id}/report` | Mustang-Prüfbericht herunterladen |

Formular-Login oder HTTP Basic; CSRF bleibt auch für POST-Anfragen aktiv. API-Clients rufen zunächst `/api/csrf` ab, behalten das Session-Cookie und senden Token und Headername bei POST mit. Beispiel: `deploy/api-example.sh` (curl und jq). Erfolgreiche Erstellung: HTTP 201; blockierte Prüfung: 422; ungültige Anfrage: 400; nicht gefunden: 404; Dienst beschäftigt: 429. Die Stapelverarbeitung nutzt Einzelaufrufe, keinen separaten Batch-Endpunkt.

## 7. Serverbetrieb und Docker

Für den JAR-Betrieb auf Linux oder Windows Server sind Java 21, LibreOffice und passende Schriftarten erforderlich. Maven wird nur für den Build benötigt.

```sh
./build.sh
export LIBREOFFICE_PATH=/usr/bin/libreoffice
export INVOICE_DATA_DIR=/srv/pdf_invoice/data
export INVOICE_USER=invoice
# Kennwort über geschützte Umgebungsvariablen bereitstellen.
./start.sh
```

Docker bündelt Laufzeit, LibreOffice und Schriften. Auf einem Linux-Docker-Host:

```sh
mkdir -p data/xlsx data/jobs
cp .env.example .env
# .env bearbeiten und ein starkes Kennwort setzen.
chmod 600 .env
sudo chown -R 10001:10001 data
docker compose up -d --build
docker compose logs -f
```

Standardmäßig nur über `127.0.0.1:8080` erreichbar. Für Remote-Zugriffe einen genehmigten HTTPS-Reverse-Proxy oder VPN mit Zugriffsbeschränkung einsetzen. Nicht direkt im Internet veröffentlichen. Die Docker-Konfiguration sieht einen nicht privilegierten Benutzer und Ressourcenlimits vor; der tatsächliche Image-Build ist noch zu testen.

Migration: Dienst stoppen, das vollständige `data/` einschließlich `registry/` konsistent sichern, Konfiguration und JAR bzw. Image auf den Zielserver übertragen, Dateirechte und Geheimnisse wiederherstellen und erneut testen. Keine parallelen Instanzen mit gemeinsamem Datenverzeichnis betreiben.

## 8. Änderungen in V3.0.2

- Dynamische Erkennung der Tabellenüberschriften und Textbereiche statt ausschließlich fester PDF-Koordinaten; strikte Prüfung von Positionsnummern und Beträgen bleibt erhalten.
- Pro Konvertierung ein eigenes LibreOffice-Profil mit `user/registrymodifications.xcu` und `SelectPdfVersion=3`. Dadurch entfallen die JSON-Anführungszeichen in der Windows-Kommandozeile.
- Prüfung der XMP-Kennzeichnung mit namensraumbewusstem DOM (`pdfaid:part=3`, `pdfaid:conformance=B`); Einbettung über `ZUGFeRDExporterFromA3`. Die XMP-Kennzeichnung allein ist kein Nachweis der PDF/A-Konformität.
- Zusätzliche Diagnosedateien `source.pdf`, `source-xmp.xml` und `error.txt` im Auftragsprotokoll, soweit die Verarbeitung diese erzeugt. Zwischen-PDFs sind keine versandfertigen E-Rechnungen.
- Gemeinsame JDK-Konfiguration über `java-env.bat`; Maven- und Docker-Version 3.0.2.

## 9. Sicherheit, Grenzen und Abnahme

Aktuell ein Serverprozess, ein gemeinsames autorisiertes Finanzkonto, synchrone Einzelverarbeitung und dateibasierte Speicherung. Keine Mandantenfähigkeit, keine benutzerspezifische Datenisolation, keine persistente asynchrone Warteschlange. Nur für einen abgeschlossenen Testbetrieb mit vertrauenswürdigen Benutzern vorgesehen. XLSX-Dateien sind auf unter 10 MB begrenzt; ZIP-Struktur und externe Beziehungen werden geprüft. Dies ersetzt keine Sicherheits-Sandbox. LibreOffice besitzt einen Konvertierungs-Timeout von 180 Sekunden; für Mustang besteht derzeit kein erzwungener Timeout.

Vor Produktionsfreigabe:

- `mvn clean verify` unter JDK 21 ausführen und vollständige Integrationstests durchführen.
- Authentifizierung, CSRF, Pfadmanipulation, Datei- und ZIP-Limits, parallele Anfragen und Dubletten prüfen.
- Echte, bestätigte Leistungsdaten und alle unterstützten Steuersätze testen; fehlerhafte Ausgaben müssen blockiert bleiben.
- EN-16931- und PDF/A-3-Konformität mit Mustang und unabhängigen Prüfwerkzeugen überprüfen; eingebettete XML mit Excel und sichtbarem PDF vergleichen.
- Zielsystem, Schriftarten, Wiederherstellung, Zugriffsschutz und Archivierungsverfahren testen. Dateispeicherung allein erfüllt keine GoBD-Anforderungen. Datenschutz, Aufbewahrung, Unveränderbarkeit und Auditierung sind organisatorisch und technisch gesondert sicherzustellen.

Bisheriger Kernregressionstest: Java 21.0.12.1 und LibreOffice 25.2.3.2 unter Linux; Excel-Import, Betragsprüfung, XML-Erstellung und einseitiger A4-Export mit PDF/A-3b-XMP-Kennzeichnung erfolgreich. Die verwendeten synthetischen Testdaten sind nicht für die Rechnungsstellung bestimmt. Die vollständige Maven-/Mustang-/PDFBox-Integration, Windows und Docker wurden bei dieser Lieferung nicht abschließend getestet.

## 10. Weiterführende Dokumentation

- [Spring Boot](https://docs.spring.io/spring-boot/4.0/reference/)
- [Mustangproject](https://www.mustangproject.org/)
- [Apache PDFBox](https://pdfbox.apache.org/)
- [LibreOffice](https://www.libreoffice.org/)
- [FeRD](https://www.ferd-net.de/)
- [BMF – FAQ zur E-Rechnung](https://www.bundesfinanzministerium.de/Content/DE/FAQ/e-rechnung.html)

Interne Unternehmenssoftware. Eine öffentliche Lizenz wird mit dieser Dokumentation nicht erteilt.
