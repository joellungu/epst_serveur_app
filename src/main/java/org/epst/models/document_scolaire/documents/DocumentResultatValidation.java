package org.epst.models.document_scolaire.documents;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "document_resultat_validation", indexes = {
        @Index(name = "idx_doc_resultat_validation_doc_date", columnList = "document_id, cree_le"),
        @Index(name = "idx_doc_resultat_validation_ligne", columnList = "ligne_id")
})
public class DocumentResultatValidation extends PanacheEntity {
    @Column(name = "document_id", nullable = false)
    public Long documentId;

    @Column(name = "import_id", nullable = false)
    public Long importId;

    @Column(name = "ligne_id", nullable = false)
    public Long ligneId;

    @Column(name = "score_egalite", nullable = false)
    public double scoreEgalite;

    @Column(name = "comparaison_json", columnDefinition = "TEXT")
    public String comparaisonJson;

    @Column(name = "action", nullable = false, length = 24)
    public String action;

    @Column(name = "acteur", length = 160)
    public String acteur;

    @Column(name = "raison", columnDefinition = "TEXT")
    public String raison;

    @Column(name = "cree_le", nullable = false)
    public LocalDateTime creeLe = LocalDateTime.now();
}
