package sophena.io.excel.biogas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellReference;

import sophena.calc.biogas.BiogasPlants;
import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.runtime.BiogasStorageProfile;
import sophena.model.HoursTrace;
import sophena.model.Stats;

/// Writes the hourly values of the plant calculation: one row for each hour of
/// the year and one column for each time series. The first row contains the
/// column headers, the second row the annual sums or averages (as formulas),
/// and the following rows the values of the hours 1 to 8760.
class HourlySheet {

	/// The index of the first data row (0-based).
	static final int FIRST_ROW = 2;

	/// The index of the last data row (0-based).
	static final int LAST_ROW = FIRST_ROW + Stats.HOURS - 1;

	/// The column of the month numbers (1 to 12).
	static final int MONTH_COL = 1;

	private final Sheet sheet;
	private final Styles styles;
	private final BiogasResult result;

	/// The column indices by their keys, see `Column#key`.
	private final Map<String, Integer> index = new HashMap<>();

	HourlySheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.sheet = sheet;
		this.styles = styles;
		this.result = result;
	}

	/// How the values of a column are aggregated in the sum row.
	enum Agg {
		SUM, AVG, NONE
	}

	/// A column of the sheet.
	///
	/// @param key A key with which the column can be found by other sheets; can
	///   be `null`.
	/// @param header The column header with the unit.
	/// @param agg The aggregation in the sum row.
	/// @param style The cell style of the values.
	/// @param fn The function that returns the value for an hour (0-based).
	private record Column(
		String key,
		String header,
		Agg agg,
		CellStyle style,
		IntToDoubleFunction fn
	) {
	}

	/// Returns the column index of the column with the given key or `-1` if
	/// there is no such column.
	int columnOf(String key) {
		var i = index.get(key);
		return i != null ? i : -1;
	}

	/// Returns the absolute range of the data rows of the given column, e.g.
	/// `Stundenwerte!$F$3:$F$8762`.
	String rangeOf(int col) {
		var c = CellReference.convertNumToColString(col);
		return BiogasResultExport.HOURLY_SHEET + "!$" + c + "$" + (FIRST_ROW + 1)
			+ ":$" + c + "$" + (LAST_ROW + 1);
	}

	void write() {
		var columns = columns();
		var months = monthsOfHours();

		// header row
		var header = sheet.createRow(0);
		String[] fixed = { "Stunde", "Monat", "Datum" };
		for (int i = 0; i < fixed.length; i++) {
			var cell = header.createCell(i);
			cell.setCellValue(fixed[i]);
			cell.setCellStyle(styles.bold());
		}
		int offset = fixed.length;
		for (int i = 0; i < columns.size(); i++) {
			var col = columns.get(i);
			var cell = header.createCell(offset + i);
			cell.setCellValue(col.header());
			cell.setCellStyle(styles.bold());
			if (col.key() != null) {
				index.put(col.key(), offset + i);
			}
		}

		// sum row
		var sumRow = sheet.createRow(1);
		var sumLabel = sumRow.createCell(2);
		sumLabel.setCellValue("Summe / Mittelwert");
		sumLabel.setCellStyle(styles.bold());
		for (int i = 0; i < columns.size(); i++) {
			var col = columns.get(i);
			if (col.agg() == Agg.NONE)
				continue;
			var c = CellReference.convertNumToColString(offset + i);
			var range = c + (FIRST_ROW + 1) + ":" + c + (LAST_ROW + 1);
			var fn = col.agg() == Agg.SUM ? "SUM" : "AVERAGE";
			var cell = sumRow.createCell(offset + i);
			cell.setCellFormula(fn + "(" + range + ")");
			cell.setCellStyle(styles.boldNumber());
		}

		// data rows
		for (int h = 0; h < Stats.HOURS; h++) {
			var row = sheet.createRow(FIRST_ROW + h);
			row.createCell(0).setCellValue(h + 1);
			row.createCell(1).setCellValue(months[h]);
			row.createCell(2).setCellValue(dateOf(h));
			for (int i = 0; i < columns.size(); i++) {
				var col = columns.get(i);
				var cell = row.createCell(offset + i);
				cell.setCellValue(col.fn().applyAsDouble(h));
				cell.setCellStyle(col.style());
			}
		}

		sheet.createFreezePane(3, FIRST_ROW);
		sheet.setColumnWidth(0, 8 * 256);
		sheet.setColumnWidth(1, 8 * 256);
		sheet.setColumnWidth(2, 18 * 256);
		for (int i = 0; i < columns.size(); i++) {
			sheet.setColumnWidth(offset + i, 22 * 256);
		}
	}

	private List<Column> columns() {
		var plant = result.plant();
		var settings = plant.settings;
		var runtime = result.runtime();
		var revs = result.revenues();
		var profile = runtime.biogasProfile();
		var num = styles.number();
		var integer = styles.integer();

		var cols = new ArrayList<Column>();

		// substrate inputs
		for (var p : plant.substrateProfiles) {
			if (p == null || p.substrate == null)
				continue;
			var values = p.hourlyValues;
			cols.add(new Column(null, "Substrat: " + p.substrate.name + " [t]",
				Agg.SUM, num, h -> Stats.get(values, h)));
		}

		// biogas and gas storage
		cols.add(new Column(Keys.BIOGAS, "Biogas [m³]", Agg.SUM, num,
			profile::volumeAt));
		cols.add(new Column(null, "Methangehalt [%]", Agg.AVG, num,
			h -> profile.methaneContentAt(h) * 100));
		var storage = BiogasStorageProfile.of(plant, runtime.runFlags())
			.orElse(() -> new double[Stats.HOURS]);
		double storageSize = runtime.gasStorageSize();
		cols.add(new Column(null, "Gasspeicherfüllstand [m³]", Agg.AVG, num,
			h -> Stats.get(storage, h)));
		cols.add(new Column(null, "Gasspeicherfüllstand [%]", Agg.AVG, num,
			h -> storageSize > 0 ? Stats.get(storage, h) / storageSize * 100 : 0));

		// runtime
		cols.add(new Column(Keys.FULL_LOAD, "Volllast [0/1]", Agg.SUM, integer,
			h -> runtime.runFlags()[h] ? 1 : 0));
		cols.add(new Column(Keys.RAMPS, "Rampen [Anzahl]", Agg.SUM, integer,
			runtime::rampsAt));
		cols.add(new Column(null, "Lastfaktor [-]", Agg.NONE, styles.factor(),
			runtime::loadFactorAt));

		// generation
		var chp = result.chp();
		cols.add(new Column(Keys.ELECTRICITY, "Strom erzeugt (brutto) [kWh]",
			Agg.SUM, num, h -> runtime.loadFactorAt(h) * chp.electricPower()));
		cols.add(new Column(null, "Wärme erzeugt (brutto) [kWh]", Agg.SUM, num,
			h -> runtime.loadFactorAt(h) * chp.thermalPower()));
		var heat = runtime.producerProfile().maxPower;
		cols.add(new Column(Keys.HEAT, "Wärme nach Wärmeverlusten [kWh]",
			Agg.SUM, num, h -> Stats.get(heat, h)));

		// feed-in and prices
		cols.add(new Column(null, "Einspeisung erlaubt [0/1]", Agg.SUM, integer,
			h -> BiogasPlants.isFeedInAllowed(plant, h) ? 1 : 0));
		var prices = plant.electricityPrices != null
			? plant.electricityPrices.values
			: null;
		cols.add(new Column(Keys.SPOT_PRICE, "Spotmarktpreis [ct/kWh]",
			Agg.AVG, num, h -> Stats.get(prices, h)));
		var mv = settings.marketValue;
		if (mv != null) {
			cols.add(new Column(null, "Monatsmarktwert [ct/kWh]", Agg.NONE, num,
				mv::monthlyValueOfHour));
		}

		// revenues
		cols.add(new Column(Keys.FUNDING, settings.isFixedRemuneration
			? "Einspeisevergütung [EUR]"
			: "Marktprämie [EUR]",
			Agg.SUM, num, h -> Stats.get(revs.feedInFunding(), h)));
		cols.add(new Column(Keys.SPOT_REVENUES, "Börsenerlös [EUR]", Agg.SUM, num,
			h -> Stats.get(revs.spotMarketRevenues(), h)));
		return cols;
	}

	/// The month (1 to 12) of each hour of the year; February has 28 days.
	static int[] monthsOfHours() {
		var months = new int[Stats.HOURS];
		int h = 0;
		for (int m = 0; m < 12; m++) {
			int hours = HoursTrace.DAYS_IN_MONTH[m] * 24;
			for (int i = 0; i < hours && h < Stats.HOURS; i++) {
				months[h++] = m + 1;
			}
		}
		return months;
	}

	/// The date and start time of the given hour, e.g. `01.01. 00:00`.
	private static String dateOf(int hour) {
		int day = hour / 24;
		int month = 0;
		while (month < 11 && day >= HoursTrace.DAYS_IN_MONTH[month]) {
			day -= HoursTrace.DAYS_IN_MONTH[month];
			month++;
		}
		return String.format("%02d.%02d. %02d:00", day + 1, month + 1, hour % 24);
	}

	/// The keys of the columns that are used by other sheets.
	static final class Keys {
		static final String BIOGAS = "biogas";
		static final String FULL_LOAD = "full_load";
		static final String RAMPS = "ramps";
		static final String ELECTRICITY = "electricity";
		static final String HEAT = "heat";
		static final String SPOT_PRICE = "spot_price";
		static final String FUNDING = "funding";
		static final String SPOT_REVENUES = "spot_revenues";

		private Keys() {
		}
	}
}
