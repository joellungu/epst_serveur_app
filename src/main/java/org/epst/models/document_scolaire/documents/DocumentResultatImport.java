package org.epst.models.document_scolaire.documents;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "document_resultat_import", indexes = {
        @Index(name = "idx_doc_resultat_import_type_annee", columnList = "type_document, annee_scolaire"),
        @Index(name = "idx_doc_resultat_import_statut", columnList = "statut")
})
public class DocumentResultatImport extends PanacheEntity {
    @Column(name = "type_document", nullable = false, length = 180)
    public String typeDocument;

    @Column(name = "annee_scolaire", nullable = false, length = 24)
    public String anneeScolaire;

    @Column(name = "nom_fichier", nullable = false, length = 240)
    public String nomFichier;

    @Column(name = "content_type", length = 160)
    public String contentType;

    @Column(name = "objet_s3", nullable = false, length = 700)
    public String objetS3;

    @Column(name = "empreinte_sha256", length = 64)
    public String empreinteSha256;

    @Column(name = "statut", nullable = false, length = 32)
    public String statut = "UPLOAD";

    @Column(name = "nombre_lignes", nullable = false)
    public long nombreLignes;

    @Column(name = "entetes_json", columnDefinition = "TEXT")
    public String entetesJson;

    @Column(name = "apercu_json", columnDefinition = "TEXT")
    public String apercuJson;

    @Column(name = "mappage_json", columnDefinition = "TEXT")
    public String mappageJson;

    @Column(name = "erreur", columnDefinition = "TEXT")
    public String erreur;

    @Column(name = "importe_par", length = 160)
    public String importePar;

    @Column(name = "cree_le", nullable = false)
    public LocalDateTime creeLe = LocalDateTime.now();

    @Column(name = "modifie_le", nullable = false)
    public LocalDateTime modifieLe = LocalDateTime.now();
}
