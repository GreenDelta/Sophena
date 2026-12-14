package sophena.io.excel.biogas;

import java.util.ArrayList;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellReference;

import sophena.calc.biogas.BiogasResult;
import sophena.io.excel.biogas.HourlySheet.Keys;

/// Writes the monthly sums of the hourly values. The values are formulas that
/// sum up the hourly values of the respective month, so that they are updated
/// when the hourly values are changed.
class MonthlySheet {

	private static final String[] MONTHS = {
		"Januar", "Februar", "März", "April", "Mai", "Juni", "Juli",
		"August", "September", "Oktober", "November", "Dezember"
	};

	private final Sheet sheet;
	private final Styles styles;
	private final BiogasResult result;
	private final HourlySheet hours;

	MonthlySheet(
		Sheet sheet, Styles styles, BiogasResult result, HourlySheet hours
	) {
		this.sheet = sheet;
		this.styles = styles;
		this.result = result;
		this.hours = hours;
	}

	private record Sum(String header, String key) {
	}

	void write() {
		var sums = new ArrayList<Sum>();
		sums.add(new Sum("Volllaststunden [h]", Keys.FULL_LOAD));
		sums.add(new Sum("Rampen [Anzahl]", Keys.RAMPS));
		sums.add(new Sum("Biogas [m³]", Keys.BIOGAS));
		sums.add(new Sum("Strom erzeugt (brutto) [kWh]", Keys.ELECTRICITY));
		sums.add(new Sum("Wärme nach Wärmeverlusten [kWh]", Keys.HEAT));
		sums.add(new Sum(result.plant().settings.isFixedRemuneration
			? "Einspeisevergütung [EUR]"
			: "Marktprämie [EUR]", Keys.FUNDING));
		sums.add(new Sum("Börsenerlös [EUR]", Keys.SPOT_REVENUES));

		var monthRange = hours.rangeOf(HourlySheet.MONTH_COL);
		var mv = result.plant().settings.marketValue;

		// header
		var header = sheet.createRow(0);
		int col = 0;
		for (var h : new String[] { "Monat", "Nr.", "Stunden [h]" }) {
			bold(header.createCell(col++), h);
		}
		for (var sum : sums) {
			bold(header.createCell(col++), sum.header());
		}
		bold(header.createCell(col++), "Ø Spotmarktpreis [ct/kWh]");
		if (mv != null) {
			bold(header.createCell(col), "Monatsmarktwert [ct/kWh]");
		}

		// month rows: 1..12 in the Excel rows 2..13
		for (int m = 1; m <= 12; m++) {
			var row = sheet.createRow(m);
			row.createCell(0).setCellValue(MONTHS[m - 1]);
			row.createCell(1).setCellValue(m);
			var criteria = "$B" + (m + 1);
			var count = row.createCell(2);
			count.setCellFormula("COUNTIF(" + monthRange + "," + criteria + ")");
			count.setCellStyle(styles.integer());
			col = 3;
			for (var sum : sums) {
				var cell = row.createCell(col++);
				int hcol = hours.columnOf(sum.key());
				if (hcol < 0)
					continue;
				cell.setCellFormula("SUMIF(" + monthRange + "," + criteria
					+ "," + hours.rangeOf(hcol) + ")");
				cell.setCellStyle(styles.number());
			}
			var avg = row.createCell(col++);
			int priceCol = hours.columnOf(Keys.SPOT_PRICE);
			avg.setCellFormula("IF(C" + (m + 1) + ">0,SUMIF(" + monthRange + ","
				+ criteria + "," + hours.rangeOf(priceCol) + ")/C" + (m + 1)
				+ ",0)");
			avg.setCellStyle(styles.number());
			if (mv != null) {
				var mvCell = row.createCell(col);
				mvCell.setCellValue(mv.monthlyValueOf(m));
				mvCell.setCellStyle(styles.number());
			}
		}

		// total row in Excel row 14
		var total = sheet.createRow(13);
		bold(total.createCell(0), "Jahr");
		int last = 3 + sums.size();
		for (int c = 2; c < last; c++) {
			var letter = CellReference.convertNumToColString(c);
			var cell = total.createCell(c);
			cell.setCellFormula("SUM(" + letter + "2:" + letter + "13)");
			cell.setCellStyle(styles.boldNumber());
		}
		var avg = total.createCell(last);
		avg.setCellFormula("AVERAGE("
			+ hours.rangeOf(hours.columnOf(Keys.SPOT_PRICE)) + ")");
		avg.setCellStyle(styles.boldNumber());

		sheet.createRow(15).createCell(0).setCellValue(
			"Die Monatswerte sind Formeln über die Spalten des Blatts "
				+ BiogasResultExport.HOURLY_SHEET + ".");

		sheet.setColumnWidth(0, 14 * 256);
		sheet.setColumnWidth(1, 6 * 256);
		for (int c = 2; c <= last + 1; c++) {
			sheet.setColumnWidth(c, 22 * 256);
		}
	}

	private void bold(org.apache.poi.ss.usermodel.Cell cell, String text) {
		cell.setCellValue(text);
		cell.setCellStyle(styles.bold());
	}
}
