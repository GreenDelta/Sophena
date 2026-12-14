package sophena.io.excel.biogas;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import sophena.calc.biogas.BiogasResult;

/// Exports the result of a biogas plant calculation to an Excel file. Besides
/// the key figures of the result editor, the file contains the parameters of
/// the plant and the hourly values of the calculation, so that the results can
/// be retraced. The sheets are:
///
/// - `Anlage`: the parameters of the plant
/// - `Kennzahlen`: the key performance indicators
/// - `Wirtschaftlichkeit`: the economic result (dynamic and static)
/// - `Investitionen`: the investment items and their annual costs
/// - `Substrate`: the substrates and the produced biogas and energy
/// - `Emissionen & PEF`: the values for the integration in a project
/// - `Monatswerte`: the monthly sums of the hourly values (formulas)
/// - `Stundenwerte`: the hourly values of the calculation
///
/// The calculated values are written as numbers. Only sums, the monthly values,
/// and the emission allocation, which depends on the useful heat of a project,
/// are written as formulas.
public class BiogasResultExport implements Runnable {

	static final String HOURLY_SHEET = "Stundenwerte";

	private final Logger log = LoggerFactory.getLogger(getClass());
	private final BiogasResult result;
	private final File file;
	private @Nullable Exception error;

	public BiogasResultExport(BiogasResult result, File file) {
		this.result = result;
		this.file = file;
	}

	/// Returns the error when the export failed, otherwise `null`.
	public @Nullable Exception error() {
		return error;
	}

	@Override
	public void run() {
		if (result == null || file == null)
			return;
		log.info("export biogas result to {}", file);
		try (var wb = createWorkbook();
				 var out = new BufferedOutputStream(new FileOutputStream(file))) {
			wb.write(out);
		} catch (Exception e) {
			error = e;
			log.error("failed to export biogas result to Excel", e);
		}
	}

	/// Creates the workbook with all sheets of the export.
	public static XSSFWorkbook createWorkbook(BiogasResult result) {
		var wb = new XSSFWorkbook();
		var styles = Styles.of(wb);

		// the sheets are created first, so that the formulas can reference
		// sheets that are written later
		var plantSheet = wb.createSheet("Anlage");
		var kpiSheet = wb.createSheet("Kennzahlen");
		var costSheet = wb.createSheet("Wirtschaftlichkeit");
		var investSheet = wb.createSheet("Investitionen");
		var substrateSheet = wb.createSheet("Substrate");
		var emissionSheet = wb.createSheet("Emissionen & PEF");
		var monthlySheet = wb.createSheet("Monatswerte");
		var hourlySheet = wb.createSheet(HOURLY_SHEET);

		new PlantSheet(plantSheet, styles, result).write();
		new KpiSheet(kpiSheet, styles, result).write();
		new CostSheet(costSheet, styles, result).write();
		new InvestmentSheet(investSheet, styles, result).write();
		new SubstrateSheet(substrateSheet, styles, result).write();
		new EmissionSheet(emissionSheet, styles, result).write();
		var hours = new HourlySheet(hourlySheet, styles, result);
		hours.write();
		new MonthlySheet(monthlySheet, styles, result, hours).write();

		// POI does not calculate the formula results; Excel should do this
		// when the file is opened
		wb.setForceFormulaRecalculation(true);
		return wb;
	}

	private XSSFWorkbook createWorkbook() {
		return createWorkbook(result);
	}
}
