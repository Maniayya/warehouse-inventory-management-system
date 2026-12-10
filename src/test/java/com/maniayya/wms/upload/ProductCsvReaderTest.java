package com.maniayya.wms.upload;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductCsvReaderTest {

    private static final String HEADER = "sku,name,unitOfMeasure,reorderLevel,unitPrice\n";

    private final ProductCsvReader reader = new ProductCsvReader();

    private List<CsvRow> read(String csv) {
        return reader.read(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readsValuesAndNormalisesTheSku() {
        CsvRow row = read(HEADER + "bolt-m8,Hex bolt,EA,200,0.15\n").getFirst();

        assertThat(row.rowNumber()).isEqualTo(2);
        assertThat(row.error()).isNull();
        assertThat(row.product().sku()).isEqualTo("BOLT-M8");
        assertThat(row.product().reorderLevel()).isEqualTo(200);
        assertThat(row.product().unitPrice()).isEqualByComparingTo(new BigDecimal("0.15"));
        assertThat(row.product().description()).isNull();   // column not in the file
    }

    @Test
    void quotedValuesMayContainCommasAndQuotes() {
        String csv = "sku,name,description,unitOfMeasure,reorderLevel,unitPrice\n"
                + "A,Gloves,\"Cut resistant, level \"\"C\"\"\",PAIR,1,2\n";

        assertThat(read(csv).getFirst().product().description()).isEqualTo("Cut resistant, level \"C\"");
    }

    @Test
    void headerMayBeInAnyOrderAndAnyCase() {
        CsvRow row = read("UNITPRICE,SKU,Name,unitofmeasure,ReorderLevel\n2.50,A,Thing,EA,3\n").getFirst();

        assertThat(row.product().sku()).isEqualTo("A");
        assertThat(row.product().reorderLevel()).isEqualTo(3);
    }

    @Test
    void excelByteOrderMarkIsIgnored() {
        assertThat(read("\uFEFF" + HEADER + "A,Thing,EA,1,1\n").getFirst().product().sku()).isEqualTo("A");
    }

    @Test
    void badNumberFailsOnlyThatRow() {
        List<CsvRow> rows = read(HEADER + "A,Thing,EA,abc,1\nB,Other,EA,1,xyz\nC,Fine,EA,1,1\n");

        assertThat(rows.get(0).error()).contains("reorderLevel");
        assertThat(rows.get(1).error()).contains("unitPrice");
        assertThat(rows.get(2).error()).isNull();
    }

    @Test
    void blankAndShortRowsBecomeNullsForTheValidatorToReport() {
        CsvRow row = read(HEADER + "A,Thing\n").getFirst();

        assertThat(row.product().unitOfMeasure()).isNull();
        assertThat(row.product().unitPrice()).isNull();
    }

    @Test
    void missingColumnRejectsTheWholeFile() {
        assertThatThrownBy(() -> read("sku,name\nA,Thing\n"))
                .isInstanceOf(CsvFileException.class)
                .hasMessageContaining("unitOfMeasure")
                .hasMessageContaining("unitPrice");
    }

    @Test
    void headerOnlyFileIsRejected() {
        assertThatThrownBy(() -> read(HEADER)).isInstanceOf(CsvFileException.class).hasMessageContaining("no data");
    }

    @Test
    void brokenQuotingIsRejected() {
        assertThatThrownBy(() -> read(HEADER + "A,\"never closed,EA,1,1\n"))
                .isInstanceOf(CsvFileException.class)
                .hasMessageContaining("not a valid CSV");
    }

    @Test
    void tooManyRowsIsRejected() {
        String csv = HEADER + "A,Thing,EA,1,1\n".repeat(ProductCsvReader.MAX_ROWS + 1);

        assertThatThrownBy(() -> read(csv)).isInstanceOf(CsvFileException.class).hasMessageContaining("more than");
    }

    /** The sample file in docs/ must stay in step with the reader. */
    @Test
    void sampleFileIsReadable() throws IOException {
        List<CsvRow> rows = reader.read(Files.readAllBytes(Path.of("docs/sample-products.csv")));

        assertThat(rows).hasSize(5);
        assertThat(rows.stream().filter(row -> row.error() != null)).hasSize(1);
    }
}
