package org.epst.services;

import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;

import jakarta.enterprise.context.ApplicationScoped;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.RandomAccessFile;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lecture ligne par ligne : le classeur national n'est jamais chargé comme workbook en mémoire. */
@ApplicationScoped
public class DocumentResultatSpreadsheetReader {

    public interface Consumer {
        void entetes(List<String> entetes) throws Exception;
        void ligne(int numeroLigne, Map<String, String> valeurs) throws Exception;
    }

    public long lire(Path fichier, String nomFichier, Consumer consumer) throws Exception {
        String extension = extension(nomFichier);
        if ("csv".equals(extension)) return lireCsv(fichier, consumer);
        if ("xlsx".equals(extension)) return lireXlsx(fichier, consumer);
        throw new IllegalArgumentException(
                "Format non pris en charge. Utilisez un fichier .xlsx ou .csv.");
    }

    private long lireCsv(Path fichier, Consumer consumer) throws Exception {
        try (BufferedReader buffered = java.nio.file.Files.newBufferedReader(
                fichier, StandardCharsets.UTF_8)) {
            buffered.mark(16_384);
            String premier = buffered.readLine();
            if (premier == null) throw new IllegalArgumentException("Le fichier CSV est vide.");
            buffered.reset();
            char separateur = separateurCsv(premier);
            try (PushbackReader reader = new PushbackReader(buffered, 1)) {
                int premierChar = reader.read();
                if (premierChar != 0xFEFF && premierChar >= 0) reader.unread(premierChar);
                CSVParser parser = new CSVParserBuilder()
                        .withSeparator(separateur)
                        .withQuoteChar('"')
                        .build();
                try (CSVReader csv = new CSVReaderBuilder(reader)
                        .withCSVParser(parser)
                        .build()) {
                    String[] entete = csv.readNext();
                    if (entete == null) throw new IllegalArgumentException("Le fichier CSV est vide.");
                    List<String> entetes = entetesUniques(entete);
                    consumer.entetes(entetes);
                    long nombre = 0;
                    String[] values;
                    int numero = 1;
                    while ((values = csv.readNext()) != null) {
                        numero++;
                        Map<String, String> row = valeurs(entetes, values);
                        if (row.values().stream().allMatch(String::isBlank)) continue;
                        consumer.ligne(numero, row);
                        nombre++;
                    }
                    return nombre;
                }
            }
        }
    }

    private long lireXlsx(Path fichier, Consumer consumer) throws Exception {
        try (OPCPackage pkg = OPCPackage.open(fichier.toFile(), PackageAccess.READ)) {
            XSSFReader xssf = new XSSFReader(pkg);
            StylesTable styles = xssf.getStylesTable();
            Path sharedStringsFile = Files.createTempFile("document-resultat-strings-", ".bin");
            try (DiskSharedStrings sharedStrings = new DiskSharedStrings(sharedStringsFile)) {
                InputStream sharedData = xssf.getSharedStringsData();
                if (sharedData != null) {
                    try (sharedData) {
                        XMLReader stringsParser = XMLHelper.newXMLReader();
                        stringsParser.setContentHandler(sharedStrings);
                        stringsParser.parse(new InputSource(sharedData));
                    }
                }
                Iterator<InputStream> sheets = xssf.getSheetsData();
                if (!sheets.hasNext()) {
                    throw new IllegalArgumentException("Aucune feuille Excel trouvée.");
                }
                try (InputStream sheet = sheets.next()) {
                    RowReader handler = new RowReader(consumer);
                    XMLReader parser = XMLHelper.newXMLReader();
                    parser.setContentHandler(new XSSFSheetXMLHandler(
                            styles, null, sharedStrings, handler,
                            new IsoDateDataFormatter(Locale.FRANCE), false));
                    parser.parse(new InputSource(sheet));
                    if (!handler.aEntetes()) {
                        throw new IllegalArgumentException(
                                "La première feuille ne contient pas d'en-tête.");
                    }
                    return handler.nombreLignes();
                }
            } finally {
                Files.deleteIfExists(sharedStringsFile);
            }
        }
    }

    /**
     * Les classeurs nationaux peuvent avoir un million de noms différents.
     * Seuls les offsets restent en mémoire ; le texte du sharedStrings.xml est
     * écrit sur disque et relu à la demande pendant le SAX de la feuille.
     */
    private static final class DiskSharedStrings extends DefaultHandler
            implements SharedStrings, AutoCloseable {
        private final RandomAccessFile file;
        private final List<Long> offsets = new ArrayList<>();
        private final List<Integer> lengths = new ArrayList<>();
        private StringBuilder current;
        private boolean inText;

        private DiskSharedStrings(Path path) throws IOException {
            file = new RandomAccessFile(path.toFile(), "rw");
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) {
            String element = elementName(localName, qName);
            if ("si".equals(element)) current = new StringBuilder(64);
            if ("t".equals(element) && current != null) inText = true;
        }

        @Override
        public void characters(char[] chars, int start, int length) {
            if (inText && current != null) current.append(chars, start, length);
        }

        @Override
        public void endElement(String uri, String localName, String qName) throws SAXException {
            String element = elementName(localName, qName);
            if ("t".equals(element)) inText = false;
            if ("si".equals(element) && current != null) {
                try {
                    byte[] value = current.toString().getBytes(StandardCharsets.UTF_8);
                    offsets.add(file.getFilePointer());
                    lengths.add(value.length);
                    file.write(value);
                    current = null;
                } catch (IOException error) {
                    throw new SAXException("Écriture de la table de chaînes impossible.", error);
                }
            }
        }

        @Override
        public XSSFRichTextString getItemAt(int index) {
            if (index < 0 || index >= offsets.size()) {
                throw new IllegalArgumentException("Index de texte Excel invalide : " + index);
            }
            try {
                byte[] value = new byte[lengths.get(index)];
                synchronized (file) {
                    file.seek(offsets.get(index));
                    file.readFully(value);
                }
                return new XSSFRichTextString(new String(value, StandardCharsets.UTF_8));
            } catch (IOException error) {
                throw new IllegalStateException("Lecture d'une valeur Excel impossible.", error);
            }
        }

        @Override public int getCount() { return offsets.size(); }
        @Override public int getUniqueCount() { return offsets.size(); }
        @Override public void close() throws IOException { file.close(); }

        private static String elementName(String localName, String qName) {
            if (localName != null && !localName.isEmpty()) return localName;
            int colon = qName == null ? -1 : qName.indexOf(':');
            return colon < 0 ? qName : qName.substring(colon + 1);
        }
    }

    /**
     * Les classeurs nationaux stockent les dates comme des nombres Excel avec
     * un format court du type m/d/yy. On les normalise en ISO yyyy-MM-dd pour
     * que la comparaison des dates de naissance soit fiable.
     */
    private static final class IsoDateDataFormatter extends DataFormatter {
        private IsoDateDataFormatter(Locale locale) {
            super(locale);
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex,
                                            String formatString,
                                            boolean use1904Windowing) {
            if (formatString != null
                    && DateUtil.isADateFormat(formatIndex, formatString)) {
                try {
                    java.time.LocalDateTime date =
                            DateUtil.getLocalDateTime(value, use1904Windowing);
                    if (date != null) {
                        return date.toLocalDate().toString();
                    }
                } catch (RuntimeException ignored) {
                    // Repli sur le formatage Excel standard ci-dessous.
                }
            }
            return super.formatRawCellContents(
                    value, formatIndex, formatString, use1904Windowing);
        }
    }

    private static class RowReader implements XSSFSheetXMLHandler.SheetContentsHandler {
        private final Consumer consumer;
        private final Map<Integer, String> cellules = new LinkedHashMap<>();
        private List<String> entetes;
        private int numeroLigneCourante;
        private long nombreLignes;

        private RowReader(Consumer consumer) {
            this.consumer = consumer;
        }

        @Override
        public void startRow(int rowNum) {
            numeroLigneCourante = rowNum + 1;
            cellules.clear();
        }

        @Override
        public void endRow(int rowNum) {
            if (cellules.isEmpty()) return;
            int max = cellules.keySet().stream().mapToInt(Integer::intValue).max().orElse(-1);
            String[] values = new String[max + 1];
            for (Map.Entry<Integer, String> cell : cellules.entrySet()) {
                values[cell.getKey()] = cell.getValue();
            }
            if (entetes == null) {
                entetes = entetesUniques(values);
                try {
                    consumer.entetes(entetes);
                } catch (Exception e) {
                    throw new IllegalStateException("Impossible d'enregistrer les en-têtes Excel.", e);
                }
                return;
            }
            Map<String, String> row = valeurs(entetes, values);
            if (row.values().stream().allMatch(String::isBlank)) return;
            try {
                consumer.ligne(numeroLigneCourante, row);
                nombreLignes++;
            } catch (Exception e) {
                throw new IllegalStateException("Impossible d'enregistrer la ligne "
                        + numeroLigneCourante + ".", e);
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue,
                         org.apache.poi.ss.usermodel.Comment comment) {
            if (cellReference == null) return;
            int index = new org.apache.poi.ss.util.CellReference(cellReference).getCol();
            cellules.put(index, formattedValue == null ? "" : formattedValue.trim());
        }

        @Override
        public void headerFooter(String text, boolean isHeader, String tagName) {
            // Les en-têtes de page Excel ne sont pas des données de colonne.
        }

        boolean aEntetes() { return entetes != null; }
        long nombreLignes() { return nombreLignes; }
    }

    private static List<String> entetesUniques(String[] source) {
        List<String> result = new ArrayList<>();
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (int i = 0; i < source.length; i++) {
            String header = source[i] == null ? "" : source[i].trim();
            if (header.startsWith("\uFEFF")) header = header.substring(1).trim();
            if (header.isEmpty()) header = "Colonne " + (i + 1);
            String base = header;
            int n = seen.merge(base.toLowerCase(Locale.ROOT), 1, Integer::sum);
            if (n > 1) header = base + " (" + n + ")";
            result.add(header);
        }
        return result;
    }

    private static Map<String, String> valeurs(List<String> entetes, String[] source) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < entetes.size(); i++) {
            result.put(entetes.get(i),
                    i < source.length && source[i] != null ? source[i].trim() : "");
        }
        return result;
    }

    private static char separateurCsv(String ligne) {
        char[] possibles = { ';', ',', '\t', '|' };
        int meilleur = 0;
        char choisi = ';';
        for (char candidat : possibles) {
            int count = 0;
            boolean quote = false;
            for (int i = 0; i < ligne.length(); i++) {
                char c = ligne.charAt(i);
                if (c == '"') quote = !quote;
                else if (c == candidat && !quote) count++;
            }
            if (count > meilleur) {
                meilleur = count;
                choisi = candidat;
            }
        }
        return choisi;
    }

    private static String extension(String fileName) {
        if (fileName == null) return "";
        int index = fileName.lastIndexOf('.');
        return index < 0 ? "" : fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }
}
