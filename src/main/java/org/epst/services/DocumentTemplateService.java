package org.epst.services;

import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.html.simpleparser.HTMLWorker;
import com.lowagie.text.html.simpleparser.StyleSheet;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import jakarta.enterprise.context.ApplicationScoped;
import org.epst.models.document_scolaire.documents.Document;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class DocumentTemplateService {

    private static final DateTimeFormatter DATE_FR =
            DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter DATE_COURTE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String POURCENTAGE_VIDE = "....";
    private static final String MENTION_VIDE = "........";

    private static final String[] OPTIONS = {
            "LATIN-PHILOSOPHIE,101",
            "MATHEMATIQUE-PHYSIQUE,102",
            "CHIMIE-BIOLOGIE,103",
            "LATIN-GREC,104",
            "LATIN-MATHEMATIQUE,105",
            "SCIENCES,106",
            "PEDAGOGIE GENERALE,201",
            "EDUCATION PHYSIQUE,202",
            "NORMALE,203",
            "PEDAGOGIE MATERNELLE,204",
            "COMMERCIALE ET GESTION,301",
            "SECRETARIAT-ADMINISTRATION,302",
            "SOCIALE,401",
            "ARTS PLASTIQUES,501",
            "ARTS DRAMATIQUES,502",
            "MUSIQUE,503",
            "ESTHETIQUE & COIFFURE,504",
            "COIFFURE,505",
            "COUPE-COUTURE,601",
            "HOTESSE D'ACCUEIL,701",
            "HOTELLERIE & RESTAURATION,702",
            "TOURISME,704",
            "AGRICULTURE GENERALE,801",
            "PECHE ET NAVIGATION,802",
            "VETERINAIRE,803",
            "INDUSTRIES AGRICOLES,804",
            "NUTRITION,805",
            "FORESTERIE,806",
            "MECANIQUE GENERALE,901",
            "MECANIQUE MACHINES-OUTILS,902",
            "ELECTRICITE,903",
            "CONSTRUCTION,904",
            "CHIMIE INDUSTRIELLE,905",
            "ELECTRONIQUE,906",
            "IMPRIMERIE,907",
            "COMMUTATION,908",
            "RADIO-TRANSMISSION,909",
            "METEOROLOGIE,910",
            "AVIATION CIVILE,911",
            "PETRO-CHIMIE,914",
            "MECANIQUE AUTOMOBILE,915",
            "CONSTRUCTION METALLIQUE,916",
            "MENUISERIE EBENISTERIE,917",
            "MINE ET GEOLOGIE,918",
            "METALLURGIE,919",
            "DESSIN DE BATIMENT,920",
            "INSTALLATION SANITAIRE,921",
            "TOLERIE,922",
            "AJUSTAGE ET SOUDURE,923"
    };

    public byte[] genererQrCode(String contenu, int taille) {
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            BitMatrix matrix = new QRCodeWriter().encode(
                    contenu, BarcodeFormat.QR_CODE, taille, taille, hints);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de générer le QR code", e);
        }
    }

    public byte[] genererPdf(Document document, byte[] qrBytes, byte[] logoBytes,
                             byte[] cachetBytes, byte[] signatureBytes) {
        try {
            String type = safe(document.documenrDemande, "Document");
            String typeNormalise = normaliser(type);
            boolean estNonDelivrance = estNonDelivrance(typeNormalise);
            boolean estEquivalence = estEquivalence(typeNormalise);
            boolean estCertification = estCertification(typeNormalise);
            boolean estAQuiDeDroit = estAQuiDeDroit(typeNormalise);

            String contenu;
            if (estNonDelivrance) {
                contenu = contenuNonDelivrance(document);
            } else if (estEquivalence) {
                contenu = contenuEquivalence(document);
            } else if (estCertification) {
                contenu = contenuCertificationReussite(document);
            } else if (estAQuiDeDroit) {
                contenu = contenuAQuiDeDroit(document);
            } else {
                contenu = contenuGenerique(document, type);
            }

            String titre = titrePour(type, typeNormalise);
            String numero = safe(document.numeroDocument,
                    "MINEDU-NC/IGE/8000/" + document.id + "/"
                            + LocalDate.now().getYear());

            boolean estSpecial = estNonDelivrance || estEquivalence
                    || estCertification || estAQuiDeDroit;
            Rectangle pageSize = estCertification
                    ? PageSize.A4.rotate()
                    : PageSize.A4;
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            com.lowagie.text.Document pdf =
                    new com.lowagie.text.Document(pageSize, 40, 40, 36,
                            estSpecial ? 100 : 130);
            PdfWriter writer = PdfWriter.getInstance(pdf, output);
            pdf.open();

            PdfContentByte cb = writer.getDirectContent();
            float margin = 40f;
            float bottomY = 35f;
            if (qrBytes != null && qrBytes.length > 0) {
                Image qr = Image.getInstance(qrBytes);
                qr.scaleAbsolute(90, 90);
                qr.setAbsolutePosition(margin, bottomY);
                cb.addImage(qr);
            }

            float echelleImages = estCertification ? 0.7f : 1f;
            if (logoBytes != null && logoBytes.length > 0) {
                Image logo = Image.getInstance(logoBytes);
                float logoLargeur = 141.7f * echelleImages;
                float logoHauteur = logoLargeur * 926f / 772f;
                logo.scaleToFit(logoLargeur, logoHauteur);
                logo.setAlignment(Element.ALIGN_CENTER);
                pdf.add(logo);
            }

            Font numeroFont = new Font(Font.TIMES_ROMAN, 14, Font.ITALIC);
            Font titleFont = new Font(
                    Font.TIMES_ROMAN, 18, Font.BOLD | Font.UNDERLINE);
            if (estAQuiDeDroit) {
                Paragraph pTitre = new Paragraph(
                        "A QUI DE DROIT N° " + numero, titleFont);
                pTitre.setAlignment(Element.ALIGN_CENTER);
                pTitre.setSpacingBefore(10);
                pTitre.setSpacingAfter(12);
                pdf.add(pTitre);
            } else if (estNonDelivrance || estEquivalence || estCertification) {
                Paragraph pTitre = new Paragraph(titre, titleFont);
                pTitre.setAlignment(Element.ALIGN_CENTER);
                pTitre.setSpacingBefore(10);
                pTitre.setSpacingAfter(4);
                pdf.add(pTitre);
                Paragraph pNumero = new Paragraph("N° " + numero, numeroFont);
                pNumero.setAlignment(Element.ALIGN_CENTER);
                pNumero.setSpacingAfter(10);
                pdf.add(pNumero);
            } else {
                Paragraph pNumero = new Paragraph("N° " + numero, numeroFont);
                pNumero.setAlignment(Element.ALIGN_CENTER);
                pNumero.setSpacingBefore(4);
                pNumero.setSpacingAfter(4);
                pdf.add(pNumero);
                Paragraph pTitre = new Paragraph(titre, titleFont);
                pTitre.setAlignment(Element.ALIGN_CENTER);
                pTitre.setSpacingAfter(10);
                pdf.add(pTitre);
            }

            StyleSheet styles = new StyleSheet();
            styles.loadTagStyle("p", "fontsize", "14");
            styles.loadTagStyle("p", "leading", "19");
            HTMLWorker worker = new HTMLWorker(pdf);
            List<Element> elements = worker.parseToList(
                    new java.io.StringReader(contenu), styles);
            int indexElement = 0;
            for (Element element : elements) {
                if (element instanceof Paragraph) {
                    Paragraph paragraphe = (Paragraph) element;
                    if (indexElement == 0 && contenu.contains("class=\"concerne\"")) {
                        paragraphe.setAlignment(Element.ALIGN_LEFT);
                        paragraphe.setSpacingAfter(12);
                    } else {
                        paragraphe.setAlignment(Element.ALIGN_JUSTIFIED);
                        paragraphe.setSpacingAfter(10);
                    }
                }
                pdf.add(element);
                indexElement++;
            }

            Font dateFont = new Font(Font.TIMES_ROMAN, 14);
            Font nomFont = new Font(Font.TIMES_ROMAN, 14, Font.BOLD);
            Font titreSignatureFont = new Font(Font.TIMES_ROMAN, 12);
            Paragraph pDate = new Paragraph(
                    "Fait à Kinshasa, le " + dateValidation(document), dateFont);
            pDate.setAlignment(Element.ALIGN_RIGHT);
            pDate.setSpacingAfter(4);
            Paragraph pNom = new Paragraph("Hubert KIMBONZA SEFU", nomFont);
            pNom.setAlignment(Element.ALIGN_RIGHT);
            pNom.setSpacingAfter(1);
            Paragraph pTitreSignature = new Paragraph(
                    "Inspecteur Général, Chef de Corps", titreSignatureFont);
            pTitreSignature.setAlignment(Element.ALIGN_RIGHT);
            pTitreSignature.setSpacingAfter(3);
            boolean aCachet = cachetBytes != null && cachetBytes.length > 0;
            boolean aSignature = signatureBytes != null && signatureBytes.length > 0;
            if (aCachet || aSignature) {
                PdfPTable tableauSignature = new PdfPTable(2);
                tableauSignature.setWidthPercentage(100);
                tableauSignature.setWidths(new float[]{2f, 3f});
                tableauSignature.setSpacingBefore(8);
                PdfPCell celluleCachet;
                if (aCachet) {
                    Image cachet = Image.getInstance(cachetBytes);
                    float tailleCachet = 102f * echelleImages;
                    cachet.scaleToFit(tailleCachet, tailleCachet);
                    celluleCachet = new PdfPCell(cachet, false);
                    celluleCachet.setHorizontalAlignment(Element.ALIGN_RIGHT);
                } else {
                    celluleCachet = new PdfPCell();
                }
                celluleCachet.setBorder(Rectangle.NO_BORDER);
                celluleCachet.setVerticalAlignment(Element.ALIGN_BOTTOM);
                tableauSignature.addCell(celluleCachet);
                PdfPCell celluleSignature = new PdfPCell();
                celluleSignature.setBorder(Rectangle.NO_BORDER);
                celluleSignature.setVerticalAlignment(Element.ALIGN_BOTTOM);
                celluleSignature.addElement(pDate);
                celluleSignature.addElement(pNom);
                celluleSignature.addElement(pTitreSignature);
                if (aSignature) {
                    Image signature = Image.getInstance(signatureBytes);
                    float signatureLargeur = 127.6f * echelleImages;
                    float signatureHauteur = signatureLargeur * 348f / 966f;
                    signature.scaleToFit(signatureLargeur, signatureHauteur);
                    signature.setAlignment(Element.ALIGN_RIGHT);
                    celluleSignature.addElement(signature);
                }
                tableauSignature.addCell(celluleSignature);
                pdf.add(tableauSignature);
            } else {
                pDate.setSpacingBefore(34);
                pdf.add(pDate);
                pdf.add(pNom);
                pdf.add(pTitreSignature);
            }

            pdf.close();
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de générer le PDF", e);
        }
    }

    public String pageAttente(Document document) {
        String titre = document == null
                ? "Document introuvable"
                : "Document en attente de validation";
        String message = document == null
                ? "Ce lien de vérification ne correspond à aucune demande."
                : "La demande n° " + esc(String.valueOf(document.id))
                    + " (" + esc(safe(document.documenrDemande, "Document")) + ") "
                    + "n'est pas encore validée. Le document sera disponible "
                    + "dès sa validation par l'administration.";
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + esc(titre) + "</title>"
                + "<style>body{margin:0;background:#eef2f7;font-family:Arial,sans-serif;}"
                + ".box{max-width:620px;margin:60px auto;background:#fff;padding:32px;"
                + "border-radius:16px;box-shadow:0 12px 30px rgba(0,0,0,.12);text-align:center;}"
                + "h1{color:#0d47a1;font-size:22px;}p{color:#37474f;line-height:1.6;}"
                + "</style></head><body><div class=\"box\"><h1>" + esc(titre)
                + "</h1><p>" + esc(message) + "</p></div></body></html>";
    }

    public String genererHtml(Document document, String publicUrl, String qrUrl,
                              String logoUrl, String cachetUrl, String signatureUrl) {
        String type = safe(document.documenrDemande, "Document");
        String typeNormalise = normaliser(type);
        boolean estNonDelivrance = estNonDelivrance(typeNormalise);
        boolean estEquivalence = estEquivalence(typeNormalise);
        boolean estCertification = estCertification(typeNormalise);
        boolean estAQuiDeDroit = estAQuiDeDroit(typeNormalise);

        String contenu;
        if (estNonDelivrance) {
            contenu = contenuNonDelivrance(document);
        } else if (estEquivalence) {
            contenu = contenuEquivalence(document);
        } else if (estCertification) {
            contenu = contenuCertificationReussite(document);
        } else if (estAQuiDeDroit) {
            contenu = contenuAQuiDeDroit(document);
        } else {
            contenu = contenuGenerique(document, type);
        }
        String titre = esc(titrePour(type, typeNormalise));
        String numero = esc(safe(document.numeroDocument,
                "MINEDU-NC/IGE/8000/" + document.id + "/"
                        + LocalDate.now().getYear()));
        String pageSize = estCertification
                ? "@page{size:A4 landscape;margin:0;}"
                : "@page{size:A4 portrait;margin:0;}";
        String sheetSize = estCertification
                ? ".sheet{width:297mm;min-height:210mm;}"
                : ".sheet{width:210mm;min-height:297mm;}";
        String logoLargeurCss = estCertification ? "35mm" : "50mm";
        String cachetLargeurCss = estCertification ? "25.2mm" : "36mm";
        String signatureLargeurCss = estCertification ? "31.5mm" : "45mm";
        String enteteDocument;
        if (estAQuiDeDroit) {
            enteteDocument = "<h1>A QUI DE DROIT N° " + numero + "</h1>";
        } else if (estNonDelivrance || estEquivalence || estCertification) {
            enteteDocument = "<h1>" + titre + "</h1>"
                    + "<div class=\"numero\">N° " + numero + "</div>";
        } else {
            enteteDocument = "<div class=\"numero\">N° " + numero + "</div>"
                    + "<h1>" + titre + "</h1>";
        }

        return "<!DOCTYPE html><html lang=\"fr\">"
                + "<head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + titre + "</title>"
                + "<style>"
                + "*{box-sizing:border-box;}"
                + pageSize
                + "body{margin:0;background:#eef2f7;font-family:'Times New Roman',Georgia,serif;color:#111;}"
                + ".toolbar{position:sticky;top:0;display:flex;gap:10px;justify-content:center;"
                + "align-items:center;padding:12px;background:#0d47a1;color:#fff;"
                + "font-family:Arial,sans-serif;z-index:10;}"
                + ".toolbar button{border:0;border-radius:8px;padding:10px 18px;background:#fff;"
                + "color:#0d47a1;font-weight:700;cursor:pointer;font-size:14px;}"
                + sheetSize
                + ".sheet{max-width:calc(100% - 24px);margin:24px auto;background:#fff;"
                + "padding:18mm 18mm;box-shadow:0 10px 30px rgba(0,0,0,.15);"
                + "display:flex;flex-direction:column;}"
                + ".header{text-align:center;}"
                + ".header img{width:" + logoLargeurCss + ";max-width:100%;height:auto;object-fit:contain;}"
                + ".numero{text-align:center;font-size:16px;font-style:italic;margin:2px 0 8px;}"
                + "h1{text-align:center;text-decoration:underline;font-size:23px;"
                + "margin:0 0 14px;letter-spacing:.4px;}"
                + ".concerne{font-size:16px;line-height:1.5;margin-bottom:14px;}"
                + "p{font-size:16px;line-height:1.55;text-align:justify;margin:0 0 12px;}"
                + ".qr-footer{margin-top:auto;padding-top:24px;display:flex;"
                + "justify-content:flex-start;}"
                + ".qr img{width:110px;height:110px;display:block;}"
                + ".signature-wrap{margin-top:30px;display:flex;justify-content:flex-end;"
                + "align-items:flex-end;gap:12px;}"
                + ".cachet{width:" + cachetLargeurCss + ";height:auto;display:block;}"
                + ".signature-bloc{text-align:right;font-size:15px;line-height:1.4;}"
                + ".signature-date{margin-bottom:3px;}"
                + ".signature-nom{font-weight:bold;font-size:15px;}"
                + ".signature-titre{font-size:12px;margin-bottom:3px;}"
                + ".signature-img{width:" + signatureLargeurCss
                + ";height:auto;display:block;margin-left:auto;}"
                + "@media print{body{background:#fff;}.toolbar{display:none!important;}"
                + ".sheet{width:auto;min-height:auto;max-width:none;margin:0;padding:12mm 14mm;"
                + "box-shadow:none;}}"
                + "@media(max-width:700px){.sheet{width:100%;padding:18px;}"
                + ".signature-wrap{justify-content:flex-start;}"
                + ".signature-bloc{text-align:left;}.signature-img{margin-left:0;}}"
                + "</style></head><body>"
                + "<div class=\"toolbar\"><button onclick=\"window.print()\">"
                + "Imprimer</button>"
                + "<button onclick=\"window.location.href='"
                + esc(publicUrl) + "/pdf'\">Télécharger le PDF</button></div>"
                + "<div class=\"sheet\">"
                + "<div class=\"header\">"
                + "<img src=\"" + esc(logoUrl) + "\" alt=\"Inspection Générale\">"
                + "</div>"
                + enteteDocument
                + contenu
                + "<div class=\"signature-wrap\">"
                + "<img class=\"cachet\" src=\"" + esc(cachetUrl) + "\" alt=\"Cachet Inspection Générale\">"
                + "<div class=\"signature-bloc\">"
                + "<div class=\"signature-date\">Fait à Kinshasa, le "
                + esc(dateValidation(document)) + "</div>"
                + "<div class=\"signature-nom\">Hubert KIMBONZA SEFU</div>"
                + "<div class=\"signature-titre\">Inspecteur Général, Chef de Corps</div>"
                + "<img class=\"signature-img\" src=\"" + esc(signatureUrl) + "\" alt=\"Signature\">"
                + "</div></div>"
                + "<div class=\"qr-footer\">"
                + "<div class=\"qr\"><img src=\"" + esc(qrUrl) + "\" alt=\"QR code de vérification\"></div>"
                + "</div></div>"
                + "<script>if(new URLSearchParams(location.search).get('print')==='1'){"
                + "window.addEventListener('load',function(){setTimeout(function(){window.print();},450);});}"
                + "</script></body></html>";
    }

    private String contenuNonDelivrance(Document document) {
        String nomComplet = maj(nomComplet(document));
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String dateNaissance = document.dateNaissance == null
                ? "Non renseignée" : DATE_FR.format(document.dateNaissance);
        String ecole = maj(safe(document.ecole, "Non renseignée"));
        String option = maj(optionLabel(document.option));
        String section = maj(sectionDepuisOption(document.option));
        String province = maj(safe(document.provinceEcole,
                safe(document.provinceEducationnel, "Non renseignée")));
        String annee = safe(document.annee, "Non renseignée");
        boolean feminin = estFeminin(document);
        String nomme = feminin ? "la nommée" : "le nommé";
        String naissance = feminin ? "née" : "né";
        String demande = feminin ? "de la prénommée" : "du prénommé";

        return "<p class=\"concerne\"><strong>Concerne :</strong> "
                + "Diplômes d'Etat de la session " + esc(annee) + " de l'Examen d'Etat "
                + "non encore rédigés<br><strong>(Dossier : " + esc(nomComplet) + ")</strong></p>"
                + "<p>Je soussigné <strong>Hubert KIMBONZA SEFU</strong>, Inspecteur Général de "
                + "l'Éducation Nationale et Nouvelle Citoyenneté, Chef de Corps et Président du Jury "
                + "de l'Examen d'État en République Démocratique du Congo, confirme par la présente "
                + "que les diplômes d'État de la session susmentionnée ne sont pas encore rédigés à ce jour, "
                + "ceci pour des raisons à la fois techniques et administratives.</p>"
                + "<p>Cette situation concerne <em>mutatis mutandis</em> " + nomme + " "
                + "<strong>" + esc(nomComplet) + "</strong>, " + naissance + " à <strong>" + esc(lieu)
                + "</strong> le <strong>" + esc(dateNaissance) + "</strong>, qui a réussi avec "
                + "<strong>" + POURCENTAGE_VIDE + " %</strong> des points en Section <strong>"
                + esc(section) + "</strong>, Option <strong>" + esc(option) + "</strong>, "
                + "dans l'établissement <strong>" + esc(ecole) + "</strong>, implanté dans la "
                + libelleProvince(province) + "<strong>" + esc(province) + "</strong>.</p>"
                + "<p>En outre, je confirme que cette situation sera normalisée dans le meilleur "
                + "délai en faveur de tous les impétrants.</p>"
                + "<p>La présente est établie à la demande " + demande
                + " pour servir et faire valoir ce que de droit.</p>";
    }

    private String contenuEquivalence(Document document) {
        String nomComplet = maj(nomComplet(document));
        String civilite = civilite(document);
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String dateNaissance = document.dateNaissance == null
                ? "Non renseignée" : DATE_COURTE.format(document.dateNaissance);
        String ecole = maj(safe(document.ecole, "Non renseignée"));
        String province = maj(safe(document.provinceEcole,
                safe(document.provinceEducationnel, "Non renseignée")));
        String option = maj(optionLabel(document.option));
        String section = maj(sectionDepuisOption(document.option));

        return "<p>Je soussigné <strong>Hubert KIMBONZA SEFU</strong>, Inspecteur Général de "
                + "l'Éducation Nationale et Nouvelle Citoyenneté en République Démocratique du Congo ;</p>"
                + "<p>Vu la loi-Cadre n°14/004 du 11 février 2014 de l'Enseignement National, "
                + "spécialement en son article 151 ;</p>"
                + "<p>Vu la demande d'équivalence introduite par " + esc(civilite) + ", "
                + "<strong>" + esc(nomComplet) + "</strong> né(e) le <strong>" + esc(dateNaissance)
                + "</strong> à <strong>" + esc(lieu) + " (RÉPUBLIQUE DÉMOCRATIQUE DU CONGO)</strong> ;</p>"
                + "<p>Après examen et vérification du <strong>DIPLÔME D'ÉTUDES SECONDAIRES</strong> "
                + "décerné(e) à <strong>" + esc(province) + " (RÉPUBLIQUE DÉMOCRATIQUE DU CONGO)</strong> "
                + "à la date du <strong>" + esc(dateValidation(document)) + "</strong> "
                + "par l'Établissement <strong>" + esc(ecole) + "</strong> avec la mention <strong>"
                + MENTION_VIDE + "</strong>, soit <strong>" + POURCENTAGE_VIDE + "%</strong>,</p>"
                + "<p>Certifie par la présente que ledit titre scolaire du niveau de "
                + "<strong>QUATRE</strong> ans des humanités est l'équivalent du "
                + "<strong>DIPLÔME D'ÉTAT</strong>, Section <strong>" + esc(section)
                + "</strong>, Option <strong>" + esc(option) + "</strong> "
                + "en République Démocratique du Congo.</p>";
    }

    private String contenuCertificationReussite(Document document) {
        String nomComplet = maj(nomComplet(document));
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String dateNaissance = document.dateNaissance == null
                ? "Non renseignée" : DATE_COURTE.format(document.dateNaissance);
        String ecole = maj(safe(document.ecole, "Non renseignée"));
        String province = maj(safe(document.provinceEcole,
                safe(document.provinceEducationnel, "Non renseignée")));
        String option = maj(optionLabel(document.option));
        String section = maj(sectionDepuisOption(document.option));
        String annee = safe(document.annee, "Non renseignée");
        boolean feminin = estFeminin(document);
        String nomme = feminin ? "la nommée" : "le nommé";
        String naissance = feminin ? "née" : "né";
        String susnomme = feminin ? "de la susnommée" : "du susnommé";

        return "<p>Je soussigné <strong>Hubert KIMBONZA SEFU</strong>, Inspecteur Général de "
                + "l'Éducation Nationale et Nouvelle Citoyenneté, Chef de Corps et Président du Jury "
                + "de l'Examen d'État, certifie que " + nomme + " <strong>" + esc(nomComplet)
                + "</strong>, " + naissance + " à <strong>" + esc(lieu) + "</strong> le <strong>"
                + esc(dateNaissance) + "</strong>, finaliste de l'établissement <strong>"
                + esc(ecole) + "</strong>, implanté dans la Province de <strong>" + esc(province)
                + "</strong>, a réussi à l'Examen d'État, session <strong>" + esc(annee)
                + "</strong>, en Section <strong>" + esc(section) + "</strong>, Option <strong>"
                + esc(option) + "</strong>, avec <strong>" + POURCENTAGE_VIDE
                + " %</strong> des points et que de ce fait, le diplôme d'État lui a été délivré le "
                + "<strong>" + esc(dateValidation(document)) + "</strong>.</p>"
                + "<p>La présente est établie en faveur " + susnomme + " pour servir et faire valoir "
                + "ce que de droit après constat de la perte de l'original de son Diplôme.</p>";
    }

    private String contenuAQuiDeDroit(Document document) {
        String nomComplet = maj(nomComplet(document));
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String dateNaissance = document.dateNaissance == null
                ? "Non renseignée" : DATE_FR.format(document.dateNaissance);
        String ecole = maj(safe(document.ecole, "Non renseignée"));
        String option = maj(optionLabel(document.option));
        String section = maj(sectionDepuisOption(document.option));
        String province = maj(safe(document.provinceEcole,
                safe(document.provinceEducationnel, "Non renseignée")));
        String annee = safe(document.annee, "Non renseignée");
        boolean feminin = estFeminin(document);
        String nomme = feminin ? "la nommée" : "le nommé";
        String naissance = feminin ? "née" : "né";
        String demande = feminin ? "de la prénommée" : "du prénommé";

        return "<p class=\"concerne\"><strong>Concerne :</strong> "
                + "Diplômes d'Etat de la session " + esc(annee) + " de l'Examen d'Etat "
                + "non encore rédigés<br><strong>(Dossier : " + esc(nomComplet) + ")</strong></p>"
                + "<p>Je soussigné <strong>Hubert KIMBONZA SEFU</strong>, Inspecteur Général de "
                + "l'Éducation Nationale et Nouvelle Citoyenneté, Chef de Corps et Président du Jury "
                + "en République Démocratique du Congo, confirme par la présente que "
                + "<strong>certains diplômes d'Etat</strong> de la session susmentionnée ne sont pas "
                + "encore rédigés à ce jour, ceci pour des raisons à la fois techniques et administratives.</p>"
                + "<p>Cette situation concerne <em>mutatis mutandis</em> " + nomme + " "
                + "<strong>" + esc(nomComplet) + "</strong>, " + naissance + " à <strong>" + esc(lieu)
                + "</strong>, le <strong>" + esc(dateNaissance) + "</strong>, qui a réussi avec "
                + "<strong>" + POURCENTAGE_VIDE + " %</strong> des points en Section <strong>"
                + esc(section) + "</strong>, Option <strong>" + esc(option) + "</strong>, "
                + "finaliste de l'établissement <strong>" + esc(ecole) + "</strong>, implanté dans la "
                + libelleProvince(province) + "<strong>" + esc(province) + "</strong>.</p>"
                + "<p>En outre, je confirme que cette situation sera normalisée dans le meilleur "
                + "délai aussi bien en faveur de tous les autres impétrants concernés.</p>"
                + "<p>La présente est établie à la demande " + demande
                + " pour servir et faire valoir ce que de droit.</p>";
    }

    private String contenuGenerique(Document document, String type) {
        String nomComplet = maj(nomComplet(document));
        String ecole = maj(safe(document.ecole, "Non renseignée"));
        String option = maj(optionLabel(document.option));
        String annee = safe(document.annee, "Non renseignée");
        String lieu = safe(document.lieuNaissance, "Non renseigné");
        String dateNaissance = document.dateNaissance == null
                ? "Non renseignée" : DATE_FR.format(document.dateNaissance);

        return "<p>Je soussigné(e), autorité compétente du Ministère de l'Éducation Nationale "
                + "et Nouvelle Citoyenneté, certifie que la demande de <strong>" + esc(type)
                + "</strong> enregistrée sous la référence <strong>"
                + esc(safe(document.reference, String.valueOf(document.id))) + "</strong> "
                + "a été examinée et validée.</p>"
                + "<p>Bénéficiaire : <strong>" + esc(nomComplet) + "</strong>, né(e) à <strong>"
                + esc(lieu) + "</strong> le <strong>" + esc(dateNaissance) + "</strong>.</p>"
                + "<p>Établissement : <strong>" + esc(ecole) + "</strong> — Option : <strong>"
                + esc(option) + "</strong> — Année scolaire : <strong>" + esc(annee) + "</strong>.</p>"
                + "<p>Le présent document est délivré pour servir et valoir ce que de droit.</p>";
    }

    private boolean estNonDelivrance(String typeNormalise) {
        return typeNormalise.contains("non delivrance de diplome");
    }

    private boolean estEquivalence(String typeNormalise) {
        return typeNormalise.contains("equivalence");
    }

    private boolean estCertification(String typeNormalise) {
        return typeNormalise.contains("reussite a l'examen d'etat")
                || typeNormalise.contains("reussite a l examen d etat");
    }

    private boolean estAQuiDeDroit(String typeNormalise) {
        if (estCertification(typeNormalise)) return false;
        return typeNormalise.contains("attestation reussite")
                || typeNormalise.contains("exetat")
                || typeNormalise.contains("a qui de droit");
    }

    private String titrePour(String type, String typeNormalise) {
        if (estCertification(typeNormalise)) {
            return "CERTIFICATION DE RÉUSSITE À L'EXAMEN D'ÉTAT";
        }
        if (estEquivalence(typeNormalise)) {
            return "ATTESTATION D'ÉQUIVALENCE";
        }
        if (estNonDelivrance(typeNormalise)) {
            return "ATTESTATION DE NON DÉLIVRANCE DE DIPLÔME";
        }
        if (estAQuiDeDroit(typeNormalise)) {
            return "A QUI DE DROIT";
        }
        return type.toUpperCase(Locale.FRENCH);
    }

    private boolean estFeminin(Document document) {
        String sexe = document.sexe == null ? "" : document.sexe.toLowerCase(Locale.FRENCH);
        return sexe.contains("femme");
    }

    private String libelleProvince(String province) {
        String p = normaliser(province);
        if (p.contains("kinshasa")) return "Ville-Province de ";
        return "Province de ";
    }

    private String dateValidation(Document document) {
        if (document.dateValidation != null && !document.dateValidation.trim().isEmpty()) {
            String valeur = document.dateValidation.trim();
            int espace = valeur.indexOf(' ');
            return espace > 0 ? valeur.substring(0, espace) : valeur;
        }
        if (document.datedemande != null && !document.datedemande.trim().isEmpty()) {
            return document.datedemande.trim();
        }
        return DATE_FR.format(LocalDate.now());
    }

    private String civilite(Document document) {
        String sexe = document.sexe == null ? "" : document.sexe.toLowerCase(Locale.FRENCH);
        return sexe.contains("femme") ? "Mademoiselle" : "Monsieur";
    }

    private String sectionDepuisOption(String valeur) {
        if (valeur == null || valeur.trim().isEmpty()) return "Non renseignée";
        String texte = valeur.trim();
        String code = texte.contains(",") ? texte.split(",")[1].trim() : texte;
        if (code.isEmpty()) return "Non renseignée";
        switch (code.charAt(0)) {
            case '1':
                return "Scientifique";
            case '2':
                return "Pédagogique";
            case '3':
                return "Technique";
            case '4':
                return "Sociale";
            case '5':
                return "Artistique";
            case '6':
                return "Technique";
            case '7':
                return "Hôtelière";
            case '8':
                return "Agricole";
            case '9':
                return "Technique";
            default:
                return "Non renseignée";
        }
    }

    private String optionLabel(String valeur) {
        if (valeur == null) return "";
        String texte = valeur.trim();
        if (texte.contains(",")) {
            return texte.split(",")[0].trim();
        }
        for (String item : OPTIONS) {
            String[] parts = item.split(",");
            if (parts.length > 1 && parts[1].equals(texte)) {
                return parts[0];
            }
            if (parts[0].equalsIgnoreCase(texte)) {
                return parts[0];
            }
        }
        return texte;
    }

    private String nomComplet(Document document) {
        return ((document.nom == null ? "" : document.nom) + " "
                + (document.postnom == null ? "" : document.postnom) + " "
                + (document.prenom == null ? "" : document.prenom)).trim();
    }

    private static String normaliser(String valeur) {
        if (valeur == null) return "";
        return java.text.Normalizer.normalize(valeur, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase();
    }

    private static String maj(String valeur) {
        return valeur == null ? "" : valeur.toUpperCase(Locale.FRENCH);
    }

    private static String safe(String valeur, String fallback) {
        return valeur == null || valeur.trim().isEmpty() ? fallback : valeur.trim();
    }

    private static String esc(String valeur) {
        if (valeur == null) return "";
        return valeur.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
