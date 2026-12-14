package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Workbook;

/// The cell styles of the biogas result export. The styles only change how
/// the numbers are displayed; the cells always contain the full precision of
/// the calculated values.
///
/// @param bold A bold text style for headers and labels.
/// @param number A number with two decimal places.
/// @param boldNumber A bold number with two decimal places, e.g. for sums.
/// @param integer A number without decimal places.
/// @param factor A number with four decimal places, e.g. for factors.
/// @param input A highlighted number that can be changed by the user and that
///   is used in formulas.
record Styles(
	CellStyle bold,
	CellStyle number,
	CellStyle boldNumber,
	CellStyle integer,
	CellStyle factor,
	CellStyle input
) {

	static Styles of(Workbook wb) {
		var boldFont = wb.createFont();
		boldFont.setBold(true);

		var bold = wb.createCellStyle();
		bold.setFont(boldFont);

		var format = wb.createDataFormat();
		var number = wb.createCellStyle();
		number.setDataFormat(format.getFormat("#,##0.00"));

		var boldNumber = wb.createCellStyle();
		boldNumber.cloneStyleFrom(number);
		boldNumber.setFont(boldFont);

		var integer = wb.createCellStyle();
		integer.setDataFormat(format.getFormat("#,##0"));

		var factor = wb.createCellStyle();
		factor.setDataFormat(format.getFormat("0.0000"));

		var input = wb.createCellStyle();
		input.cloneStyleFrom(number);
		input.setFont(boldFont);
		input.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
		input.setFillPattern(FillPatternType.SOLID_FOREGROUND);

		return new Styles(bold, number, boldNumber, integer, factor, input);
	}
}
