package sophena.io.excel.biogas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Files;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Test;

import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.SubstrateInput;
import sophena.calc.biogas.TestPlant;
import sophena.model.Stats;
import sophena.model.biogas.BiogasPlant;
import sophena.model.biogas.ElectricityMarketValue;
import sophena.model.biogas.MarketPriceLimit;

/// Checks that the sums of the hourly values and the formulas of the export
/// reproduce the values of the biogas result.
public class BiogasResultExportTest {

	@Test
	public void writesAllSheets() throws Exception {
		var result = calculate(fixedRemunerationPlant());
		try (var wb = BiogasResultExport.createWorkbook(result)) {
			String[] names = {
				"Anlage", "Kennzahlen", "Wirtschaftlichkeit", "Investitionen",
				"Substrate", "Emissionen & PEF", "Monatswerte", "Stundenwerte",
			};
			assertEquals(names.length, wb.getNumberOfSheets());
			for (int i = 0; i < names.length; i++) {
				assertEquals(names[i], wb.getSheetName(i));
			}
			var hours = wb.getSheet("Stundenwerte");
			assertEquals(HourlySheet.LAST_ROW, hours.getLastRowNum());
			assertEquals(8760, hours.getRow(HourlySheet.LAST_ROW)
				.getCell(0).getNumericCellValue(), 0);
			assertEquals(12, hours.getRow(HourlySheet.LAST_ROW)
				.getCell(HourlySheet.MONTH_COL).getNumericCellValue(), 0);
			assertEquals("31.12. 23:00", hours.getRow(HourlySheet.LAST_ROW)
				.getCell(2).getStringCellValue());
		}
	}

	@Test
	public void hourlySumsMatchResultWithFixedRemuneration() throws Exception {
		var result = calculate(fixedRemunerationPlant());
		checkSums(result, "Einspeisevergütung [EUR]");
	}

	@Test
	public void hourlySumsMatchResultWithMarketPremium() throws Exception {
		var plant = TestPlant.of(1600, 4, h -> (h % 24) - 4.0);
		plant.duration = 20;
		var settings = plant.settings;
		settings.isFixedRemuneration = false;
		settings.marketPremiumValue = 20;
		settings.marketPriceLimit = MarketPriceLimit.BELOW_ZERO;
		settings.eligibleQuarterHours = 8000;
		var mv = new ElectricityMarketValue();
		mv.name = "Test";
		mv.value = 8;
		mv.monthlyValues = new double[12];
		for (int m = 0; m < 12; m++) {
			mv.monthlyValues[m] = 5 + m;
		}
		settings.marketValue = mv;

		var result = calculate(plant);
		checkSums(result, "Marktprämie [EUR]");
	}

	@Test
	public void writesSubstrateInput() throws Exception {
		var plant = fixedRemunerationPlant();
		// the test plant only defines the hourly substrate values, but the
		// fuel energy is calculated from the annual mass
		var profile = plant.substrateProfiles.getFirst();
		profile.annualMass = Stats.sum(profile.hourlyValues);
		var substrate = profile.substrate;
		substrate.co2Emissions = 120;
		substrate.primaryEnergyFactor = 0.5;
		var result = calculate(plant);
		var input = SubstrateInput.of(result.plant());
		assertTrue(input.fuelEnergy() > 0);

		try (var wb = evaluated(result)) {
			var sheet = wb.getSheet("Emissionen & PEF");
			assertEquals(input.fuelEnergy(),
				valueOf(sheet, "Brennstoffenergie"), 1e-6);
			assertEquals(120,
				valueOf(sheet, "CO2-Emissionsfaktor der Substrate"), 1e-6);
			assertEquals(0.5,
				valueOf(sheet, "Primärenergiefaktor der Substrate"), 1e-6);
		}
	}

	@Test
	public void writesSellableHeat() throws Exception {
		var plant = fixedRemunerationPlant();
		plant.settings.fermenterHeatShare = 20;
		plant.settings.unusedHeatShare = 10;
		var result = calculate(plant);
		double expected = result.revenues().totalGeneratedHeat() * 0.7;
		assertTrue(expected > 0);
		try (var wb = evaluated(result)) {
			var sheet = wb.getSheet("Wirtschaftlichkeit");
			assertEquals(expected, valueOf(sheet, "Verkaufbare Wärme", 2), 1e-6);
		}
	}

	@Test
	public void writesFile() throws Exception {
		var result = calculate(fixedRemunerationPlant());
		var file = Files.createTempFile("biogas_export_", ".xlsx").toFile();
		try {
			var export = new BiogasResultExport(result, file);
			export.run();
			assertNull(export.error());
			assertTrue(file.length() > 0);
			try (var wb = new XSSFWorkbook(file)) {
				assertNotNull(wb.getSheet("Stundenwerte"));
			}
		} finally {
			Files.deleteIfExists(file.toPath());
		}
	}

	private static BiogasPlant fixedRemunerationPlant() {
		// prices with negative values in the night hours
		var plant = TestPlant.of(1600, 4, h -> (h % 24) - 4.0);
		plant.duration = 20;
		plant.settings.isFixedRemuneration = true;
		plant.settings.feedInTariff = 15;
		return plant;
	}

	private static BiogasResult calculate(BiogasPlant plant) {
		return BiogasResult.calculate(plant).orElseThrow();
	}

	/// Checks that the sum row of the hourly sheet and the total row of the
	/// monthly sheet match the values of the result.
	private void checkSums(BiogasResult result, String fundingHeader)
		throws Exception {
		var runtime = result.runtime();
		var revs = result.revenues();
		try (var wb = evaluated(result)) {
			var hours = wb.getSheet("Stundenwerte");
			var months = wb.getSheet("Monatswerte");
			check(hours, months, "Strom erzeugt (brutto) [kWh]",
				runtime.generatedElectricity());
			check(hours, months, "Wärme nach Wärmeverlusten [kWh]",
				revs.totalGeneratedHeat());
			check(hours, months, fundingHeader, revs.feedInFundingSum());
			check(hours, months, "Börsenerlös [EUR]",
				revs.spotMarketRevenuesSum());
			check(hours, months, "Biogas [m³]",
				Stats.sum(runtime.biogasProfile().volume()));

			int fullLoad = 0;
			for (var flag : runtime.runFlags()) {
				if (flag) {
					fullLoad++;
				}
			}
			assertEquals(fullLoad, sumOf(hours, "Volllast [0/1]"), 1e-9);
			assertEquals(fullLoad,
				totalOf(months, "Volllaststunden [h]"), 1e-9);
			assertEquals(8760, totalOf(months, "Stunden [h]"), 1e-9);
		}
	}

	private void check(Sheet hours, Sheet months, String header, double expected) {
		assertTrue(header + " should not be 0", expected != 0);
		assertEquals(header, expected, sumOf(hours, header), 1e-6);
		assertEquals(header, expected, totalOf(months, header), 1e-6);
	}

	/// Creates the workbook and evaluates all formulas.
	private static Workbook evaluated(BiogasResult result) {
		var wb = BiogasResultExport.createWorkbook(result);
		FormulaEvaluator evaluator = wb.getCreationHelper()
			.createFormulaEvaluator();
		evaluator.evaluateAll();
		return wb;
	}

	/// The value of the sum row of the hourly sheet in the given column.
	private static double sumOf(Sheet hours, String header) {
		return numberOf(hours.getRow(1).getCell(columnOf(hours, header)));
	}

	/// The value of the total row of the monthly sheet in the given column.
	private static double totalOf(Sheet months, String header) {
		return numberOf(months.getRow(13).getCell(columnOf(months, header)));
	}

	/// The value in the second column of the row with the given label.
	private static double valueOf(Sheet sheet, String label) {
		return valueOf(sheet, label, 1);
	}

	/// The value in the given column of the row with the given label.
	private static double valueOf(Sheet sheet, String label, int col) {
		for (var row : sheet) {
			var first = row.getCell(0);
			if (first != null
				&& first.getCellType() == CellType.STRING
				&& label.equals(first.getStringCellValue()))
				return numberOf(row.getCell(col));
		}
		fail("no row with label " + label);
		return 0;
	}

	private static int columnOf(Sheet sheet, String header) {
		var row = sheet.getRow(0);
		for (var cell : row) {
			if (header.equals(cell.getStringCellValue()))
				return cell.getColumnIndex();
		}
		fail("no column " + header + " in sheet " + sheet.getSheetName());
		return -1;
	}

	private static double numberOf(Cell cell) {
		assertNotNull(cell);
		return cell.getNumericCellValue();
	}
}
