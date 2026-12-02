package za.co.mafori.creditadvisory.report.workbook;

import java.util.Optional;
import za.co.mafori.creditadvisory.imports.register.ImportDictionary;
import za.co.mafori.creditadvisory.imports.register.RegisterField;

/**
 * What a day sheet's column heading stands for: the same lookup the import uses
 * (import_header_aliases), so "GROECRY" is GROCERY and "ID NUMBER " is the ID
 * column, in both directions.
 */
public interface HeaderLookup {

    Optional<RegisterField> field(String heading);

    Optional<String> productCode(String heading);

    static HeaderLookup of(ImportDictionary dictionary) {
        return new HeaderLookup() {
            @Override
            public Optional<RegisterField> field(String heading) {
                return dictionary.field(heading);
            }

            @Override
            public Optional<String> productCode(String heading) {
                return dictionary.productCodeOf(heading);
            }
        };
    }
}
