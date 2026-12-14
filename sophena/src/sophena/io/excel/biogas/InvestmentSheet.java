package sophena.io.excel.biogas;

import java.util.ArrayList;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellReference;
import org.openlca.commons.Strings;

import sophena.Labels;
import sophena.calc.biogas.BiogasResult;
import sophena.calc.costs.CostResultItem;
import sophena.utils.Enums;

/// Writes the investment items of the plant with their parameters and the
/// annual costs (dynamic values) as they are shown on the investment page of
/// the result editor.
class InvestmentSheet {

	private final Sheet sheet;
	private final Styles styles;
	private final BiogasResult result;

	InvestmentSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.sheet = sheet;
		this.styles = styles;
		this.result = result;
	}

	void write() {
		String[] columns = {
			"Produktbereich",
			"Produkt",
			"Investitionskosten [EUR]",
			"Gesamtinvestition [EUR]",
			"Nutzungsdauer [a]",
			"Instandsetzung [%]",
			"Wartung und Inspektion [%]",
			"Aufwand für Bedienen [h/a]",
			"Kapitalgebundene Kosten [EUR/a]",
			"Bedarfsgebundene Kosten [EUR/a]",
			"Betriebsgebundene Kosten [EUR/a]",
		};
		var header = sheet.createRow(0);
		for (int i = 0; i < columns.length; i++) {
			var cell = header.createCell(i);
			cell.setCellValue(columns[i]);
			cell.setCellStyle(styles.bold());
		}

		var items = new ArrayList<>(result.costs().items);
		items.sort((a, b) -> {
			int c = Enums.compare(a.productType(), b.productType());
			return c != 0
				? c
				: Strings.compareIgnoreCase(a.asset(), b.asset());
		});

		int row = 1;
		for (var item : items) {
			write(row, item);
			row++;
		}

		// the sum row
		if (row > 1) {
			var r = sheet.createRow(row);
			var label = r.createCell(0);
			label.setCellValue("Summe");
			label.setCellStyle(styles.bold());
			for (int col : new int[] { 2, 3, 8, 9, 10 }) {
				var c = CellReference.convertNumToColString(col);
				var cell = r.createCell(col);
				cell.setCellFormula("SUM(" + c + "2:" + c + row + ")");
				cell.setCellStyle(styles.boldNumber());
			}
		}

		sheet.setColumnWidth(0, 30 * 256);
		sheet.setColumnWidth(1, 40 * 256);
		for (int i = 2; i < columns.length; i++) {
			sheet.setColumnWidth(i, 22 * 256);
		}
	}

	private void write(int row, CostResultItem item) {
		var r = sheet.createRow(row);
		var inv = item.investment();
		r.createCell(0).setCellValue(Labels.getPlural(item.productType()));
		r.createCell(1).setCellValue(item.asset());
		num(r, 2, inv.initialInvestment());
		num(r, 3, inv.investment());
		var lifetime = r.createCell(4);
		lifetime.setCellValue(inv.lifetime());
		lifetime.setCellStyle(styles.integer());
		num(r, 5, inv.repair());
		num(r, 6, inv.maintenance());
		num(r, 7, inv.operation());
		num(r, 8, item.capitalCosts());
		num(r, 9, item.demandRelatedCosts());
		num(r, 10, item.operationRelatedCosts());
	}

	private void num(org.apache.poi.ss.usermodel.Row r, int col, double value) {
		var cell = r.createCell(col);
		cell.setCellValue(value);
		cell.setCellStyle(styles.number());
	}
}
