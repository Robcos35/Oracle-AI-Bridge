package com.rcosentino.oracleaibridge.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Configuration for oracle-ai-bridge.data.* properties.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "oracle-ai-bridge.data")
public class DataProperties {

    private String defaultMode = "schema_only";

    /**
     * Column names considered sensitive (PII, financial, credentials).
     * Matched case-insensitively both by exact name and by column name patterns.
     */
    private List<String> sensitiveColumns = List.of(
            "COD_FIS",
            "COD_FIS_COOB",
            "NOMINATIVO",
            "INDIRIZZO",
            "EMAIL",
            "TELEFONO"
    );

    /** Settings for DATI_MOCK anonymization behaviour. */
    private MockProperties mock = new MockProperties();

    // -------------------------------------------------------------------------

    @Getter
    @Setter
    public static class MockProperties {

        /**
         * If true, columns whose names look like technical identifiers
         * (ANNO, EMISSIONE, PRG_EMI, PRO_INV, ID, COD, ...) are kept real
         * even if they contain numeric values.
         */
        private boolean keepTechnicalColumns = true;

        /**
         * If true, numeric columns matching amountColumnPatterns are rounded
         * to the nearest 100 to mask the exact amount while keeping the
         * order of magnitude.
         */
        private boolean maskAmounts = false;

        /**
         * If true, date-looking values (YYYY-MM-DD or YYYY-MM-DDTHH:mm:ss)
         * are shifted by +shiftDatesDays days.
         */
        private boolean shiftDates = false;

        /**
         * Number of days to shift date values when shiftDates is true.
         * A positive value shifts dates into the future.
         */
        private int shiftDatesDays = 30;

        /**
         * Column name substrings (case-insensitive) that identify amount columns.
         * Only used when maskAmounts is true.
         */
        private List<String> amountColumnPatterns = List.of(
                "IMPORTO", "AMMONTARE", "VALORE", "TOTALE",
                "IMPONIBILE", "IVA", "NETTO", "LORDO", "SALDO",
                "DEBITO", "CREDITO", "RATA", "SANZIONE", "INTERESS"
        );
    }
}
