package org.epst.models.document_scolaire.documents;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "document_resultat_import_ligne", indexes = {
        @Index(name = "idx_doc_resultat_ligne_import", columnList = "import_id, numero_ligne"),
        @Index(name = "idx_doc_resultat_ligne_nom", columnList = "import_id, nom_index"),
        @Index(name = "idx_doc_resultat_ligne_date", columnList = "import_id, date_index"),
        @Index(name = "idx_doc_resultat_ligne_ecole", columnList = "import_id, ecole_index")
})
public class DocumentResultatImportLigne extends PanacheEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "import_id", nullable = false)
    public DocumentResultatImport importation;

    @Column(name = "numero_ligne", nullable = false)
    public int numeroLigne;

    @Column(name = "valeurs_json", nullable = false, columnDefinition = "TEXT")
    public String valeursJson;

    @Column(name = "nom_index", length = 700)
    public String nomIndex;

    @Column(name = "date_index", length = 32)
    public String dateIndex;

    @Column(name = "ecole_index", length = 500)
    public String ecoleIndex;

    @Column(name = "annee_index", length = 32)
    public String anneeIndex;

    @Column(name = "option_index", length = 280)
    public String optionIndex;

    @Column(name = "reference_index", length = 180)
    public String referenceIndex;
}
