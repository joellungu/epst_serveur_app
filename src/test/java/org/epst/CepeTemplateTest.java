package org.epst;

import org.epst.models.document_scolaire.documents.Document;
import org.epst.services.DocumentTemplateService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CepeTemplateTest {
    @Test
    void genereCertificatFinEtudesPrimaires() {
        DocumentTemplateService service = new DocumentTemplateService();
        Document d = new Document();
        d.id = 999L;
        d.nom = "KANDOMBUA";
        d.postnom = "RUTH";
        d.prenom = "TEST";
        d.sexe = "Femme";
        d.lieuNaissance = "Kinshasa";
        d.dateNaissance = LocalDate.of(1994, 6, 1);
        d.provinceEducationnel = "Kinshasa-Plateau";
        d.ecole = "Conscience Complexe Scolaire";
        d.option = "101";
        d.annee = "2024-2025";
        d.documenrDemande = "Certificat d'étude primaire";
        d.dateValidation = "24/12/2026 10:15:00";
        d.reference = "TEST-CEPE";
        d.resultatPourcentage = "55";
        d.resultatChamps = new LinkedHashMap<>();
        d.resultatChamps.put("Pourcentage", "55");
        d.photo = new byte[]{1, 2, 3};

        byte[] qr = service.genererQrCode(
                "https://example.com/documentscolaire/public/tok", 360);
        byte[] pdf = service.genererPdf(d, qr, null, null, null);
        assertTrue(pdf.length > 10000);

        String html = service.genererHtml(d,
                "https://example.com/documentscolaire/public/tok",
                "https://example.com/documentscolaire/qrcode/tok",
                "https://example.com/logo_inspection_generale.png",
                "https://example.com/cachet.png",
                "https://example.com/signature.png");
        assertTrue(html.contains("doc_cepe_fond.jpg"));
        assertTrue(html.contains("CINQUANTE-CINQ"));
        assertTrue(html.contains("KINSHASA-PLATEAU"));
        assertTrue(html.contains("class=\"qr\""));
        assertFalse(html.contains("class=\"photo\""));
    }
}
