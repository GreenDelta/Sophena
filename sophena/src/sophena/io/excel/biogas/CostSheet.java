package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Sheet;

import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.costs.BiogasCostCalculator;
import sophena.calc.biogas.costs.BiogasCostResult.Summary;

/// Writes the economic result of the plant with the dynamic and static values
/// as they are shown on the economic page of the result editor.
class CostSheet {

	private final Sheet sheet;
	private final Styles styles;
	private final BiogasResult result;
	private int row = 0;

	CostSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.sheet = sheet;
		this.styles = styles;
		this.result = result;
	}

	void write() {
		var dyn = result.costs().dynamicTotal;
		var stat = result.costs().staticTotal;

		var header = sheet.createRow(row++);
		String[] columns = { "Position", "dynamisch", "statisch", "Einheit" };
		for (int i = 0; i < columns.length; i++) {
			var cell = header.createCell(i);
			cell.setCellValue(columns[i]);
			cell.setCellStyle(styles.bold());
		}

		section("Investitionen");
		row("Investitionskosten", dyn, stat, s -> s.investments, "EUR");
		row("Investitionsförderung", dyn, stat, s -> s.investmentFunding, "EUR");
		boldRow("Finanzierungsbedarf", dyn, stat,
			s -> s.investments - s.investmentFunding, "EUR");

		section("Jährliche Kosten");
		row("Kapitalgebundene Kosten", dyn, stat, s -> s.capitalCosts, "EUR/a");
		row("Bedarfsgebundene Kosten", dyn, stat,
			s -> s.consumptionCosts, "EUR/a");
		row("Betriebsgebundene Kosten", dyn, stat, s -> s.operationCosts, "EUR/a");
		row("Sonstige Kosten", dyn, stat, s -> s.otherAnnualCosts, "EUR/a");
		boldRow("Gesamtkosten", dyn, stat, s -> s.totalAnnualCosts, "EUR/a");
		row("Direktvermarkterzahlungen", dyn, stat,
			s -> s.directMarketerPayment, "EUR/a");

		section("Jährliche Erlöse");
		row("Jährliche Förderung", dyn, stat, s -> s.annualFunding, "EUR/a");
		row("Marktprämie / Einspeisevergütung", dyn, stat,
			s -> s.feedInFundingRevenues, "EUR/a");
		row("Marktwert", dyn, stat, s -> s.referenceMarketRevenues, "EUR/a");
		row("Strommehrerlöse", dyn, stat, s -> s.additionalRevenues, "EUR/a");
		row("Stromerlöse gesamt", dyn, stat, s -> s.revenuesElectricity, "EUR/a");
		row("Wärmeerlöse", dyn, stat, s -> s.revenuesHeat, "EUR/a");
		boldRow("Gesamterlöse", dyn, stat, s -> s.totalRevenues, "EUR/a");

		section("Wärmepreise");
		boldRow("Wärmepreis - Gesamtkapitalrentabilität", dyn, stat,
			s -> s.heatPriceCapitalReturnRate, "EUR/MWh");
		boldRow("Wärmepreis - Jahresüberschuss", dyn, stat,
			s -> s.heatPriceAnnualSurplus, "EUR/MWh");

		heatSales();

		sheet.setColumnWidth(0, 45 * 256);
		sheet.setColumnWidth(1, 18 * 256);
		sheet.setColumnWidth(2, 18 * 256);
		sheet.setColumnWidth(3, 12 * 256);
	}

	/// Writes the heat amounts that are used for the heat revenues.
	private void heatSales() {
		var plant = result.plant();
		double generated = result.revenues().totalGeneratedHeat();
		section("Wärmeverkauf");
		single("Erzeugte Wärme (nach Wärmeverlusten)", generated, "kWh/a");
		single("Fermenterheizungswärme",
			plant.settings.fermenterHeatShare, "%");
		single("Ungenutzte Wärme", plant.settings.unusedHeatShare, "%");
		single("Verkaufbare Wärme",
			BiogasCostCalculator.sellableHeatOf(plant, generated), "kWh/a");
		single("Wärmepreis (Standard)", result.defaultHeatPrice(), "EUR/MWh");
		var r = sheet.createRow(row++);
		r.createCell(0).setCellValue(
			"Der Standard-Wärmepreis ist der größere der beiden statischen "
				+ "Wärmepreise.");
	}

	private interface Field {
		double get(Summary s);
	}

	private void section(String title) {
		row++;
		var r = sheet.createRow(row++);
		var cell = r.createCell(0);
		cell.setCellValue(title);
		cell.setCellStyle(styles.bold());
	}

	private void row(
		String label, Summary dyn, Summary stat, Field field, String unit
	) {
		write(label, dyn, stat, field, unit, styles.number(), null);
	}

	private void boldRow(
		String label, Summary dyn, Summary stat, Field field, String unit
	) {
		write(label, dyn, stat, field, unit, styles.boldNumber(), styles.bold());
	}

	private void write(
		String label, Summary dyn, Summary stat, Field field, String unit,
		CellStyle numStyle, CellStyle labelStyle
	) {
		var r = sheet.createRow(row++);
		var labelCell = r.createCell(0);
		labelCell.setCellValue(label);
		if (labelStyle != null) {
			labelCell.setCellStyle(labelStyle);
		}
		var d = r.createCell(1);
		d.setCellValue(field.get(dyn));
		d.setCellStyle(numStyle);
		var s = r.createCell(2);
		s.setCellValue(field.get(stat));
		s.setCellStyle(numStyle);
		r.createCell(3).setCellValue(unit);
	}

	private void single(String label, double value, String unit) {
		var r = sheet.createRow(row++);
		r.createCell(0).setCellValue(label);
		var cell = r.createCell(2);
		cell.setCellValue(value);
		cell.setCellStyle(styles.number());
		r.createCell(3).setCellValue(unit);
	}
}
