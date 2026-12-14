package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.SubstrateInput;

/// Writes the substrates of the plant with their properties. The total fuel
/// energy and the energy-weighted averages of the emission and primary energy
/// factors (see `SubstrateInput`) are written in the last row, as they are
/// used for the project integration.
class SubstrateSheet {

	private final Sheet sheet;
	private final Styles styles;
	private final BiogasResult result;

	SubstrateSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.sheet = sheet;
		this.styles = styles;
		this.result = result;
	}

	void write() {
		String[] columns = {
			"Substrat",
			"Jahresmenge [t/a]",
			"Trockensubstanz [%]",
			"Organische Trockensubstanz [% TS]",
			"Biogasertrag [m³/t oTS]",
			"Methangehalt [%]",
			"CO2-Emissionen [g CO2 eq./kWh]",
			"Primärenergiefaktor [-]",
			"Substratkosten [EUR/t]",
			"Brennstoffenergie [kWh/a]",
		};
		var header = sheet.createRow(0);
		for (int i = 0; i < columns.length; i++) {
			var cell = header.createCell(i);
			cell.setCellValue(columns[i]);
			cell.setCellStyle(styles.bold());
		}

		int row = 1;
		for (var p : result.plant().substrateProfiles) {
			if (p == null || p.substrate == null)
				continue;
			var s = p.substrate;

			var r = sheet.createRow(row++);
			r.createCell(0).setCellValue(s.name);
			num(r, 1, p.annualMass, styles.number());
			num(r, 2, s.dryMatter, styles.number());
			num(r, 3, s.organicDryMatter, styles.number());
			num(r, 4, s.biogasProduction, styles.number());
			num(r, 5, s.methaneContent, styles.number());
			num(r, 6, s.co2Emissions, styles.number());
			num(r, 7, s.primaryEnergyFactor, styles.factor());
			num(r, 8, p.substrateCosts, styles.number());
		}

		// the totals and weighted averages as they are used in the calculation
		var input = SubstrateInput.of(result.plant());
		var r = sheet.createRow(row);
		var label = r.createCell(0);
		label.setCellValue("Summe / energiegewichteter Mittelwert");
		label.setCellStyle(styles.bold());
		num(r, 1, input.mass(), styles.boldNumber());
		num(r, 6, input.co2Factor(), styles.boldNumber());
		num(r, 7, input.primaryEnergyFactor(), styles.factor());
		num(r, 9, input.fuelEnergy(), styles.boldNumber());

		row += 2;
		info(row++, "Die Brennstoffenergie ist der Energiegehalt des Methans "
			+ "aus allen Substraten; dies ist der Brennstoffeinsatz der Anlage "
			+ "in der Projektberechnung.");
		info(row, "Die stündlichen Substratmengen stehen im Blatt "
			+ BiogasResultExport.HOURLY_SHEET + ".");

		sheet.setColumnWidth(0, 40 * 256);
		for (int i = 1; i < columns.length; i++) {
			sheet.setColumnWidth(i, 20 * 256);
		}
	}

	private void num(Row r, int col, double value, CellStyle style) {
		var cell = r.createCell(col);
		cell.setCellValue(value);
		cell.setCellStyle(style);
	}

	private void info(int row, String text) {
		sheet.createRow(row).createCell(0).setCellValue(text);
	}
}
