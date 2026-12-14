package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

/// A row based writer for sheets with a simple table layout: a label in the
/// first column, a value in the second column, a unit in the third column, and
/// an optional note in the fourth column. Each method writes one row and moves
/// to the next row.
class TableWriter {

	final Sheet sheet;
	final Styles styles;
	private int row = 0;

	TableWriter(Sheet sheet, Styles styles) {
		this.sheet = sheet;
		this.styles = styles;
	}

	/// Writes the given column headers in bold format.
	TableWriter header(String... columns) {
		var r = nextRow();
		for (int i = 0; i < columns.length; i++) {
			text(r, i, columns[i], styles.bold());
		}
		return this;
	}

	/// Writes a section title in bold format. When the section is not the first
	/// row of the sheet, an empty row is added before the title.
	TableWriter section(String title) {
		if (row > 0) {
			row++;
		}
		var r = nextRow();
		text(r, 0, title, styles.bold());
		return this;
	}

	/// Writes a row with a text value.
	TableWriter text(String label, String value) {
		return text(label, value, null);
	}

	/// Writes a row with a text value and a note.
	TableWriter text(String label, String value, String note) {
		var r = nextRow();
		text(r, 0, label, null);
		text(r, 1, value, null);
		if (note != null) {
			text(r, 3, note, null);
		}
		return this;
	}

	/// Writes a row with a number that is formatted with two decimal places.
	Cell num(String label, double value, String unit) {
		return num(label, value, unit, styles.number());
	}

	/// Writes a row with a number in the given style.
	Cell num(String label, double value, String unit, CellStyle style) {
		var r = nextRow();
		text(r, 0, label, null);
		var cell = r.createCell(1);
		cell.setCellValue(value);
		cell.setCellStyle(style);
		text(r, 2, unit, null);
		return cell;
	}

	/// Writes a note into the current row of the fourth column. This should be
	/// called directly after a value was written.
	TableWriter note(String note) {
		var r = sheet.getRow(row - 1);
		if (r != null) {
			text(r, 3, note, null);
		}
		return this;
	}

	/// Writes a free text into the first column of the next row.
	TableWriter info(String text) {
		var r = nextRow();
		text(r, 0, text, null);
		return this;
	}

	/// Sets the column widths of the table layout.
	void finish() {
		sheet.setColumnWidth(0, 50 * 256);
		sheet.setColumnWidth(1, 20 * 256);
		sheet.setColumnWidth(2, 15 * 256);
		sheet.setColumnWidth(3, 60 * 256);
	}

	private Row nextRow() {
		var r = sheet.createRow(row);
		row++;
		return r;
	}

	private static void text(Row row, int col, String value, CellStyle style) {
		if (value == null)
			return;
		var cell = row.createCell(col);
		cell.setCellValue(value);
		if (style != null) {
			cell.setCellStyle(style);
		}
	}
}
