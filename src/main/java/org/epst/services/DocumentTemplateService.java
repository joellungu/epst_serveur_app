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

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
            if (estNouveauDocument(typeNormalise)) {
                return genererPdfNouveauDocument(document, typeNormalise, qrBytes);
            }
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

    private static class ChampDocument {
        final float x;
        final float y;
        final float w;
        final float h;
        final String text;
        final float fontSize;
        final boolean bold;
        final int align; // 0 = gauche, 1 = centre, 2 = droite

        ChampDocument(float x, float y, float w, float h, String text,
                      float fontSize, boolean bold, int align) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.text = text == null ? "" : text;
            this.fontSize = fontSize;
            this.bold = bold;
            this.align = align;
        }
    }

    private String nomFondNouveauDocument(String typeNormalise) {
        if (estDiplomeAptitude(typeNormalise)) return "doc_dap_fond.jpg";
        if (estBrevetSpecialisation(typeNormalise)) return "doc_brevet_fond.jpg";
        if (estCertificatEtudePrimaire(typeNormalise)) return "doc_cepe_fond.jpg";
        return "doc_certificat_fond.jpg";
    }

    private float[] boitePhotoNouveauDocument(String typeNormalise) {
        if (estDiplomeAptitude(typeNormalise)) {
            return new float[]{711f, 595f, 79f, 73f};
        }
        if (estBrevetSpecialisation(typeNormalise)) {
            return new float[]{738f, 614f, 66f, 80f};
        }
        if (estCertificatEtudePrimaire(typeNormalise)) {
            return new float[]{0f, 0f, 0f, 0f};
        }
        return new float[]{736f, 613f, 65f, 80f};
    }

    private boolean aPhotoNouveauDocument(String typeNormalise) {
        // Le CEPE ne comporte pas d'emplacement photo : le cadre jaune est
        // réservé au sceau du pool d'inspection.
        return !estCertificatEtudePrimaire(typeNormalise);
    }

    private float[] boiteQrNouveauDocument(String typeNormalise) {
        // Le DAP dispose d'un emplacement QR prévu dans sa maquette.
        if (estDiplomeAptitude(typeNormalise)) {
            return new float[]{76f, 584f, 82f};
        }
        if (estCertificatEtudePrimaire(typeNormalise)) {
            // Le QR code est placé dans le cadre blanc prévu pour le sceau.
            return new float[]{772f, 625.5f, 56f};
        }
        // Les deux autres fonds ont été cadrés sans la souche de gauche.
        // Leur QR est placé dans la marge basse, hors des champs du titre.
        return new float[]{40f, 736f, 64f};
    }

    private float tailleChamp(ChampDocument c) {
        float facteur = c.bold ? 0.58f : 0.54f;
        float max = c.w / Math.max(1f, c.text.length() * facteur);
        return Math.max(7.5f, Math.min(c.fontSize, max));
    }

    private byte[] chargerRessource(String nom) {
        try (InputStream is = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("META-INF/resources/" + nom)) {
            if (is == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int lus;
            while ((lus = is.read(buffer)) > 0) {
                out.write(buffer, 0, lus);
            }
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private String sessionDepuisAnnee(Document document) {
        String annee = safe(document.annee, "");
        if (annee.contains("-")) {
            String[] parties = annee.split("-");
            if (parties.length > 1 && !parties[parties.length - 1].trim().isEmpty()) {
                return parties[parties.length - 1].trim();
            }
        }
        if (annee.matches("\\d{4}")) return annee;
        return String.valueOf(LocalDate.now().getYear());
    }

    private String dateNaissanceCourte(Document document) {
        return document.dateNaissance == null
                ? "Non renseignée" : DATE_COURTE.format(document.dateNaissance);
    }

    private List<ChampDocument> champsNouveauDocument(Document document,
                                                       String typeNormalise) {
        List<ChampDocument> champs = new ArrayList<>();
        String nom = maj(nomComplet(document));
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String dateN = dateNaissanceCourte(document);
        String option = maj(optionLabel(document.option));
        String section = maj(sectionDepuisOption(document.option));
        String provinceEdu = maj(safe(document.provinceEducationnel,
                safe(document.provinceEcole, "Non renseignée")));
        String session = sessionDepuisAnnee(document);
        String dateDoc = dateValidation(document);
        String reference = safe(document.reference, String.valueOf(document.id));
        String anneeCourante = String.valueOf(LocalDate.now().getYear());

        if (estCertificatEtudePrimaire(typeNormalise)) {
            return champsCertificatEtudePrimaire(document);
        }

        if (estDiplomeAptitude(typeNormalise)) {
            champs.add(new ChampDocument(346, 405, 535, 20, nom, 12.5f, true, 0));
            champs.add(new ChampDocument(118, 443, 410, 20, lieu, 12f, true, 0));
            champs.add(new ChampDocument(546, 443, 290, 20, dateN, 12f, true, 1));
            champs.add(new ChampDocument(413, 467, 36, 18, session, 13f, true, 1));
            champs.add(new ChampDocument(179, 552, 245, 19, section, 12f, true, 0));
            champs.add(new ChampDocument(492, 552, 305, 19, option, 12f, true, 0));
            champs.add(new ChampDocument(582, 572, 145, 20, dateDoc, 12f, true, 1));
        } else if (estBrevetSpecialisation(typeNormalise)) {
            champs.add(new ChampDocument(438, 132, 252, 20, provinceEdu, 13.5f, true, 0));
            champs.add(new ChampDocument(220, 366, 587, 20, nom, 13.5f, true, 0));
            champs.add(new ChampDocument(144, 396, 446, 20, lieu, 13.5f, true, 0));
            champs.add(new ChampDocument(615, 396, 192, 20, dateN, 13.5f, true, 1));
            champs.add(new ChampDocument(234, 420, 574, 19,
                    "DIPLÔME D'APTITUDE PROFESSIONNELLE     N° " + reference,
                    10.5f, true, 0));
            champs.add(new ChampDocument(503, 452, 297, 19, session, 13.5f, true, 0));
            champs.add(new ChampDocument(568, 516, 246, 20, option, 12f, true, 0));
            champs.add(new ChampDocument(434, 583, 345, 21,
                    "Fait à KINSHASA, le " + dateDoc, 12.5f, true, 0));
        } else {
            champs.add(new ChampDocument(644, 166, 150, 22,
                    "N° " + reference + " / " + anneeCourante, 11.5f, true, 1));
            champs.add(new ChampDocument(196, 304, 609, 21, nom, 13.5f, true, 0));
            champs.add(new ChampDocument(120, 334, 446, 21, lieu, 13.5f, true, 0));
            champs.add(new ChampDocument(590, 334, 212, 21, dateN, 13.5f, true, 1));
            champs.add(new ChampDocument(304, 621, 390, 22,
                    "Fait à KINSHASA, le " + dateDoc, 13.5f, true, 0));
        }
        return champs;
    }

    private List<ChampDocument> champsCertificatEtudePrimaire(Document document) {
        List<ChampDocument> champs = new ArrayList<>();
        String nom = maj(nomComplet(document));
        String lieu = maj(safe(document.lieuNaissance, "Non renseigné"));
        String provinceEdu = maj(safe(document.provinceEducationnel,
                safe(document.provinceEcole, "Non renseignée")));

        champs.add(new ChampDocument(441.6f, 111.9f, 258.8f, 21.3f,
                provinceEdu, 12.8f, true, 0));
        champs.add(new ChampDocument(213.9f, 395.1f, 525.6f, 21.3f,
                nom, 13.5f, true, 0));

        String sexe = codeSexe(document);
        if ("M".equals(sexe)) {
            champs.add(new ChampDocument(810.5f, 387.9f, 21.2f, 17.1f,
                    "X", 12.5f, true, 1));
        } else if ("F".equals(sexe)) {
            champs.add(new ChampDocument(810.5f, 407.0f, 21.2f, 17.6f,
                    "X", 12.5f, true, 1));
        }

        champs.add(new ChampDocument(134.7f, 435.0f, 467.3f, 21.2f,
                lieu, 13.5f, true, 0));

        if (document.dateNaissance != null) {
            String jour = String.format("%02d", document.dateNaissance.getDayOfMonth());
            String mois = String.format("%02d", document.dateNaissance.getMonthValue());
            String annee = String.format("%04d", document.dateNaissance.getYear());
            ajouterCases(champs, 436.1f, 20.8f, 14.5f,
                    new float[]{632.3f, 655.1f}, new float[]{20.4f, 20.5f}, jour);
            ajouterCases(champs, 436.1f, 20.8f, 14.5f,
                    new float[]{686.3f, 709.1f}, new float[]{20.4f, 20.4f}, mois);
            ajouterCases(champs, 436.1f, 20.8f, 14.5f,
                    new float[]{743.0f, 765.8f, 789.1f, 811.9f},
                    new float[]{20.4f, 20.5f, 20.4f, 20.4f}, annee);
        }

        String session = chiffresSession(document);
        if (session.length() == 4) {
            ajouterCases(champs, 474.6f, 20.8f, 15f,
                    new float[]{741.6f, 764.5f, 787.8f, 810.6f},
                    new float[]{20.5f, 20.4f, 20.4f, 20.4f}, session);
        }

        Integer pourcentage = pourcentageEntier(document);
        if (pourcentage != null && pourcentage >= 0 && pourcentage <= 100) {
            String lettres = nombreEnLettres(pourcentage);
            if (!lettres.isEmpty()) {
                champs.add(new ChampDocument(232.4f, 507.9f, 346.9f, 21.3f,
                        lettres, 13f, true, 1));
            }
            if (pourcentage < 10) {
                champs.add(new ChampDocument(788.4f, 510.5f, 20.4f, 17.8f,
                        String.valueOf(pourcentage), 14f, true, 1));
            } else if (pourcentage < 100) {
                champs.add(new ChampDocument(765.5f, 510.5f, 20.5f, 17.8f,
                        String.valueOf(pourcentage / 10), 14f, true, 1));
                champs.add(new ChampDocument(788.4f, 510.5f, 20.4f, 17.8f,
                        String.valueOf(pourcentage % 10), 14f, true, 1));
            } else {
                champs.add(new ChampDocument(765.5f, 510.5f, 43.3f, 17.8f,
                        "100", 11.5f, true, 1));
            }
        }

        LocalDate dateDoc = datePourCases(document);
        champs.add(new ChampDocument(479.5f, 577.2f, 135.2f, 20.0f,
                "KINSHASA", 12.5f, true, 1));
        champs.add(new ChampDocument(632.9f, 578.0f, 38.6f, 18.4f,
                String.format("%02d", dateDoc.getDayOfMonth()), 12.5f, true, 1));
        champs.add(new ChampDocument(681.9f, 578.0f, 38.4f, 18.4f,
                String.format("%02d", dateDoc.getMonthValue()), 12.5f, true, 1));
        champs.add(new ChampDocument(747.2f, 578.0f, 35.5f, 18.4f,
                String.format("%02d", dateDoc.getYear() % 100), 12.5f, true, 1));
        return champs;
    }

    private void ajouterCases(List<ChampDocument> champs, float y, float h,
                              float fontSize, float[] xs, float[] ws, String valeur) {
        if (valeur == null) return;
        for (int i = 0; i < valeur.length() && i < xs.length; i++) {
            champs.add(new ChampDocument(xs[i], y, ws[i], h,
                    String.valueOf(valeur.charAt(i)), fontSize, true, 1));
        }
    }

    private String codeSexe(Document document) {
        String sexe = normaliser(document.sexe);
        if (sexe.isEmpty()) return "";
        if (sexe.contains("femme") || sexe.contains("feminin")
                || sexe.equals("f")) return "F";
        if (sexe.contains("homme") || sexe.contains("masculin")
                || sexe.equals("m")) return "M";
        return "";
    }

    private String chiffresSession(Document document) {
        String session = sessionDepuisAnnee(document).replaceAll("\\D", "");
        if (session.length() >= 4) return session.substring(session.length() - 4);
        while (session.length() < 4) session = "0" + session;
        return session;
    }

    private LocalDate datePourCases(Document document) {
        String raw = dateValidation(document);
        if (raw != null) {
            java.util.regex.Matcher jourMois = java.util.regex.Pattern
                    .compile("(\\d{1,2})/(\\d{1,2})/(\\d{4})").matcher(raw);
            if (jourMois.find()) {
                try {
                    return LocalDate.of(Integer.parseInt(jourMois.group(3)),
                            Integer.parseInt(jourMois.group(2)),
                            Integer.parseInt(jourMois.group(1)));
                } catch (Exception ignored) {
                    // Format invalide : on essaie le format ISO puis la date du jour.
                }
            }
            java.util.regex.Matcher iso = java.util.regex.Pattern
                    .compile("(\\d{4})-(\\d{2})-(\\d{2})").matcher(raw);
            if (iso.find()) {
                try {
                    return LocalDate.of(Integer.parseInt(iso.group(1)),
                            Integer.parseInt(iso.group(2)),
                            Integer.parseInt(iso.group(3)));
                } catch (Exception ignored) {
                    // Date impossible : retour à la date du jour.
                }
            }
        }
        return LocalDate.now();
    }

    private Integer pourcentageEntier(Document document) {
        String value = safe(document.resultatPourcentage, "").trim();
        if (value.isEmpty() && document.resultatChamps != null) {
            for (Map.Entry<String, String> entry : document.resultatChamps.entrySet()) {
                String label = normaliser(entry.getKey());
                if (label.contains("pourcentage") || label.equals("total")) {
                    value = safe(entry.getValue(), "").trim();
                    if (!value.isEmpty()) break;
                }
            }
        }
        if (value.isEmpty()) return null;
        value = value.replace("%", "").replace(",", ".").trim();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("-?\\d+(?:\\.\\d+)?").matcher(value);
        if (!matcher.find()) return null;
        try {
            double nombre = Double.parseDouble(matcher.group());
            if (Double.isNaN(nombre) || Double.isInfinite(nombre)) return null;
            return (int) Math.round(nombre);
        } catch (Exception e) {
            return null;
        }
    }

    private String nombreEnLettres(int nombre) {
        if (nombre < 0 || nombre > 100) return "";
        String[] unites = {"zero", "un", "deux", "trois", "quatre", "cinq",
                "six", "sept", "huit", "neuf", "dix", "onze", "douze",
                "treize", "quatorze", "quinze", "seize", "dix-sept",
                "dix-huit", "dix-neuf"};
        String[] dizaines = {"", "", "vingt", "trente", "quarante",
                "cinquante", "soixante", "", "quatre-vingt", ""};
        if (nombre <= 19) return maj(unites[nombre]);
        if (nombre == 100) return "CENT";
        if (nombre < 70) {
            int dizaine = nombre / 10;
            int unite = nombre % 10;
            if (unite == 0) return maj(dizaines[dizaine]);
            if (unite == 1) return maj(dizaines[dizaine] + " et un");
            return maj(dizaines[dizaine] + "-" + unites[unite]);
        }
        if (nombre < 80) {
            int reste = nombre - 60;
            if (reste == 11) return "SOIXANTE ET ONZE";
            return maj("soixante-" + unites[reste]);
        }
        if (nombre == 80) return "QUATRE-VINGTS";
        return maj("quatre-vingt-" + unites[nombre - 80]);
    }

    private String pourcentagePosition(float valeur, float total) {
        return String.format(Locale.US, "%.4f", (valeur / total) * 100f);
    }

    private String genererHtmlNouveauDocument(Document document,
                                              String typeNormalise,
                                              String publicUrl,
                                              String qrUrl,
                                              String baseAssets) {
        final float largeurPage = 885f;
        final float hauteurPage = 800f;
        String fond = nomFondNouveauDocument(typeNormalise);
        String titre = esc(titrePour(
                safe(document.documenrDemande, "Document"), typeNormalise));
        StringBuilder champsHtml = new StringBuilder();
        for (ChampDocument c : champsNouveauDocument(document, typeNormalise)) {
            float taille = tailleChamp(c);
            String justify = c.align == 1 ? "center" : c.align == 2 ? "flex-end" : "flex-start";
            String textAlign = c.align == 1 ? "center" : c.align == 2 ? "right" : "left";
            champsHtml.append("<div class=\"champ\" style=\"")
                    .append("left:").append(pourcentagePosition(c.x, largeurPage)).append("%;")
                    .append("top:").append(pourcentagePosition(c.y, hauteurPage)).append("%;")
                    .append("width:").append(pourcentagePosition(c.w, largeurPage)).append("%;")
                    .append("height:").append(pourcentagePosition(c.h, hauteurPage)).append("%;")
                    .append("font-size:").append(String.format(Locale.US, "%.2f", taille)).append("pt;")
                    .append("justify-content:").append(justify).append(";")
                    .append("text-align:").append(textAlign).append(";\">")
                    .append(esc(c.text))
                    .append("</div>");
        }
        String qrHtml = "";
        if (qrUrl != null && !qrUrl.trim().isEmpty()) {
            float[] boiteQr = boiteQrNouveauDocument(typeNormalise);
            qrHtml = "<img class=\"qr\" src=\"" + esc(qrUrl) + "\" alt=\"QR code de vérification\" style=\""
                    + "left:" + pourcentagePosition(boiteQr[0], largeurPage) + "%;"
                    + "top:" + pourcentagePosition(boiteQr[1], hauteurPage) + "%;"
                    + "width:" + pourcentagePosition(boiteQr[2], largeurPage) + "%;"
                    + "height:" + pourcentagePosition(boiteQr[2], hauteurPage) + "%;\">";
        }
        String photoHtml = "";
        if (aPhotoNouveauDocument(typeNormalise)
                && document.photo != null && document.photo.length > 0
                && publicUrl != null && !publicUrl.trim().isEmpty()) {
            float[] boite = boitePhotoNouveauDocument(typeNormalise);
            photoHtml = "<img class=\"photo\" src=\"" + esc(publicUrl) + "/photo\" alt=\"Photo\" style=\""
                    + "left:" + pourcentagePosition(boite[0], largeurPage) + "%;"
                    + "top:" + pourcentagePosition(boite[1], hauteurPage) + "%;"
                    + "width:" + pourcentagePosition(boite[2], largeurPage) + "%;"
                    + "height:" + pourcentagePosition(boite[3], hauteurPage) + "%;\">";
        }
        String pdfUrl = esc(publicUrl) + "/pdf";
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + titre + "</title>"
                + "<style>"
                + "*{box-sizing:border-box;}"
                + "@page{size:885pt 800pt;margin:0;}"
                + "body{margin:0;background:#eef2f7;"
                + "font-family:'Book Antiqua','Palatino Linotype',Georgia,serif;}"
                + ".toolbar{position:sticky;top:0;display:flex;gap:10px;justify-content:center;"
                + "align-items:center;padding:12px;background:#0d47a1;color:#fff;"
                + "font-family:Arial,sans-serif;z-index:10;}"
                + ".toolbar button{border:0;border-radius:8px;padding:10px 18px;background:#fff;"
                + "color:#0d47a1;font-weight:700;cursor:pointer;font-size:14px;}"
                + ".sheet{position:relative;width:885pt;height:800pt;margin:24px auto;"
                + "background:#fff;overflow:hidden;box-shadow:0 10px 30px rgba(0,0,0,.15);}"
                + ".fond{position:absolute;left:0;top:0;width:100%;height:100%;object-fit:fill;}"
                + ".champ{position:absolute;display:flex;align-items:center;background:#fff;"
                + "color:#000;font-weight:700;line-height:1;white-space:nowrap;overflow:hidden;"
                + "text-transform:uppercase;padding:0 1.5pt;}"
                + ".qr{position:absolute;display:block;background:#fff;}"
                + ".photo{position:absolute;display:block;background:#fff;object-fit:contain;}"
                + "@media print{body{background:#fff;}.toolbar{display:none!important;}"
                + ".sheet{width:885pt;height:800pt;margin:0;box-shadow:none;}}"
                + "</style></head><body>"
                + "<div class=\"toolbar\"><button onclick=\"window.print()\">Imprimer</button>"
                + "<button onclick=\"window.location.href='" + pdfUrl + "'\">Télécharger le PDF</button></div>"
                + "<div class=\"sheet\">"
                + "<img class=\"fond\" src=\"" + esc(baseAssets + "/" + fond) + "\" alt=\"Fond officiel\">"
                + photoHtml
                + champsHtml
                + qrHtml
                + "</div>"
                + "<script>if(new URLSearchParams(location.search).get('print')==='1'){"
                + "window.addEventListener('load',function(){setTimeout(function(){window.print();},450);});}"
                + "</script></body></html>";
    }

    private byte[] genererPdfNouveauDocument(Document document,
                                             String typeNormalise,
                                             byte[] qrBytes) {
        try {
            String fond = nomFondNouveauDocument(typeNormalise);
            byte[] fondBytes = chargerRessource(fond);
            Rectangle pageSize = new Rectangle(885f, 800f);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            com.lowagie.text.Document pdf =
                    new com.lowagie.text.Document(pageSize, 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(pdf, output);
            pdf.open();
            PdfContentByte cb = writer.getDirectContent();
            float pageH = pageSize.getHeight();
            if (fondBytes != null) {
                Image fondImage = Image.getInstance(fondBytes);
                fondImage.scaleAbsolute(pageSize.getWidth(), pageH);
                fondImage.setAbsolutePosition(0, 0);
                cb.addImage(fondImage);
            }
            if (aPhotoNouveauDocument(typeNormalise)
                    && document.photo != null && document.photo.length > 0) {
                float[] boite = boitePhotoNouveauDocument(typeNormalise);
                try {
                    Image photo = Image.getInstance(document.photo);
                    photo.scaleToFit(boite[2], boite[3]);
                    float px = boite[0] + (boite[2] - photo.getScaledWidth()) / 2f;
                    float py = pageH - boite[1] - boite[3]
                            + (boite[3] - photo.getScaledHeight()) / 2f;
                    photo.setAbsolutePosition(px, py);
                    cb.addImage(photo);
                } catch (Exception ignored) {
                    // Photo illisible : le cadre reste vide.
                }
            }
            for (ChampDocument c : champsNouveauDocument(document, typeNormalise)) {
                cb.saveState();
                cb.setColorFill(Color.WHITE);
                cb.rectangle(c.x, pageH - c.y - c.h, c.w, c.h);
                cb.fill();
                cb.restoreState();
                float taille = tailleChamp(c);
                Font font = new Font(Font.TIMES_ROMAN, taille,
                        c.bold ? Font.BOLD : Font.NORMAL);
                int alignment = c.align == 1 ? Element.ALIGN_CENTER
                        : c.align == 2 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT;
                float xTexte = c.align == 1 ? c.x + c.w / 2f
                        : c.align == 2 ? c.x + c.w - 1.5f : c.x + 1.5f;
                float yBaseline = pageH - c.y - c.h / 2f - taille * 0.33f;
                ColumnText.showTextAligned(cb, alignment,
                        new Paragraph(c.text, font), xTexte, yBaseline, 0);
            }
            if (qrBytes != null && qrBytes.length > 0) {
                float[] boiteQr = boiteQrNouveauDocument(typeNormalise);
                Image qr = Image.getInstance(qrBytes);
                qr.scaleAbsolute(boiteQr[2], boiteQr[2]);
                qr.setAbsolutePosition(boiteQr[0], pageH - boiteQr[1] - boiteQr[2]);
                cb.addImage(qr);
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
        if (estNouveauDocument(typeNormalise)) {
            String suffixeLogo = "/logo_inspection_generale.png";
            String baseAssets = "";
            if (logoUrl != null && logoUrl.endsWith(suffixeLogo)) {
                baseAssets = logoUrl.substring(0, logoUrl.length() - suffixeLogo.length());
            }
            return genererHtmlNouveauDocument(
                    document, typeNormalise, publicUrl, qrUrl, baseAssets);
        }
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
                + "<strong>" + pourcentage(document) + " %</strong> des points en Section <strong>"
                + esc(section) + "</strong>, Option <strong>" + esc(option) + "</strong>, "
                + "dans l'établissement <strong>" + esc(ecole) + "</strong>, implanté dans la "
                + libelleProvince(province) + "<strong>" + esc(province) + "</strong>.</p>"
                + "<p>En outre, je confirme que cette situation sera normalisée dans le meilleur "
                + "délai en faveur de tous les impétrants.</p>"
                + "<p>La présente est établie à la demande " + demande
                + " pour servir et faire valoir ce que de droit.</p>"
                + blocResultats(document, false);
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
                + mention(document) + "</strong>, soit <strong>" + pourcentage(document) + "%</strong>,</p>"
                + "<p>Certifie par la présente que ledit titre scolaire du niveau de "
                + "<strong>QUATRE</strong> ans des humanités est l'équivalent du "
                + "<strong>DIPLÔME D'ÉTAT</strong>, Section <strong>" + esc(section)
                + "</strong>, Option <strong>" + esc(option) + "</strong> "
                + "en République Démocratique du Congo.</p>"
                + blocResultats(document, false);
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
                + esc(option) + "</strong>, avec <strong>" + pourcentage(document)
                + " %</strong> des points et que de ce fait, le diplôme d'État lui a été délivré le "
                + "<strong>" + esc(dateValidation(document)) + "</strong>.</p>"
                + "<p>La présente est établie en faveur " + susnomme + " pour servir et faire valoir "
                + "ce que de droit après constat de la perte de l'original de son Diplôme.</p>"
                + blocResultats(document, false);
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
                + "<strong>" + pourcentage(document) + " %</strong> des points en Section <strong>"
                + esc(section) + "</strong>, Option <strong>" + esc(option) + "</strong>, "
                + "finaliste de l'établissement <strong>" + esc(ecole) + "</strong>, implanté dans la "
                + libelleProvince(province) + "<strong>" + esc(province) + "</strong>.</p>"
                + "<p>En outre, je confirme que cette situation sera normalisée dans le meilleur "
                + "délai aussi bien en faveur de tous les autres impétrants concernés.</p>"
                + "<p>La présente est établie à la demande " + demande
                + " pour servir et faire valoir ce que de droit.</p>"
                + blocResultats(document, false);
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
                + "<p>Le présent document est délivré pour servir et valoir ce que de droit.</p>"
                + blocResultats(document, true);
    }

    private String pourcentage(Document document) {
        String value = safe(document.resultatPourcentage, POURCENTAGE_VIDE).trim();
        return value.endsWith("%") ? value.substring(0, value.length() - 1).trim() : value;
    }

    private String mention(Document document) {
        return esc(safe(document.resultatMention, MENTION_VIDE));
    }

    private String blocResultats(Document document, boolean inclurePourcentageEtMention) {
        if (document.resultatChamps == null || document.resultatChamps.isEmpty()) return "";
        StringBuilder html = new StringBuilder("<table class=\"resultats-archive\">")
                .append("<thead><tr><th>Élément</th><th>Résultat</th></tr></thead><tbody>");
        int lignes = 0;
        for (Map.Entry<String, String> entry : document.resultatChamps.entrySet()) {
            String label = safe(entry.getKey(), "").trim();
            String normalized = normaliser(label);
            if (!inclurePourcentageEtMention
                    && (normalized.equals("pourcentage") || normalized.equals("mention"))
                    || safe(entry.getValue(), "").isBlank()) continue;
            html.append("<tr><th>").append(esc(label)).append("</th><td>")
                    .append(esc(entry.getValue())).append("</td></tr>");
            lignes++;
        }
        if (lignes == 0) return "";
        return html.append("</tbody></table>").toString();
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

    private boolean estDiplomeAptitude(String typeNormalise) {
        return typeNormalise.contains("diplome d'aptitude");
    }

    private boolean estBrevetSpecialisation(String typeNormalise) {
        return typeNormalise.contains("brevet de specialisation");
    }

    private boolean estCertificatAptitudeEnseignement(String typeNormalise) {
        return typeNormalise.contains("certificat d'aptitude")
                && typeNormalise.contains("enseignement");
    }

    private boolean estCertificatEtudePrimaire(String typeNormalise) {
        if (typeNormalise == null) return false;
        String type = typeNormalise.replace('’', '\'');
        return type.contains("certificat d'etude primaire")
                || type.contains("certificat d etude primaire")
                || type.contains("certificat de fin d'etudes primaires")
                || type.contains("certificat de fin d etudes primaires")
                || type.contains("cepe")
                || type.contains("enafep");
    }

    private boolean estNouveauDocument(String typeNormalise) {
        return estDiplomeAptitude(typeNormalise)
                || estBrevetSpecialisation(typeNormalise)
                || estCertificatAptitudeEnseignement(typeNormalise)
                || estCertificatEtudePrimaire(typeNormalise);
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
        if (estDiplomeAptitude(typeNormalise)) {
            return "DIPLÔME D'APTITUDE PROFESSIONNELLE";
        }
        if (estBrevetSpecialisation(typeNormalise)) {
            return "BREVET DE SPÉCIALISATION PROFESSIONNELLE ET PÉDAGOGIQUE";
        }
        if (estCertificatAptitudeEnseignement(typeNormalise)) {
            return "CERTIFICAT D'APTITUDE PROFESSIONNELLE EN ENSEIGNEMENT "
                    + "DES SIX PREMIÈRES ANNÉES DE L'ÉDUCATION DE BASE";
        }
        if (estCertificatEtudePrimaire(typeNormalise)) {
            return "CERTIFICAT DE FIN D'ÉTUDES PRIMAIRES";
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
