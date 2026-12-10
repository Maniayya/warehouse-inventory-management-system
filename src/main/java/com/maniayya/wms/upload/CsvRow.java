package com.maniayya.wms.upload;

import com.maniayya.wms.product.dto.ProductRequest;

/**
 * One data row. Either "product" is filled, or "error" says why the row could not be read.
 *
 * @param rowNumber as a spreadsheet shows it: the header is row 1
 */
public record CsvRow(long rowNumber, ProductRequest product, String error) {
}
