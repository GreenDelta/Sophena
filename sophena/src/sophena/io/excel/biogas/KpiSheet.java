package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.Sheet;

import sophena.calc.biogas.BiogasResult;
import sophena.model.Stats;

/// Writes the key performance indicators of the result editor and some further
/// annual values that are directly taken from the result.
class KpiSheet {

	private final BiogasResult result;
	private final TableWriter w;

	KpiSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.result = result;
		this.w = new TableWriter(sheet, styles);
	}

	void write() {
		var settings = result.plant().settings;
		var runtime = result.runtime();
		var revs = result.revenues();
		var integer = w.styles.integer();

		w.header("Kennzahl", "Wert", "Einheit", "Status");

		w.section("Betriebsviertelstunden");
		w.num("Betriebsviertelstunden bei < 0 ct/kWh",
			revs.quarterHoursBelowZero(), "BVh/a", integer);
		w.num("Betriebsviertelstunden bei ≤ 2 ct/kWh",
			revs.quarterHoursBelowTwo(), "BVh/a", integer);
		w.num("Summe der Betriebsviertelstunden",
			revs.totalQuarterHours(), "BVh/a", integer);
		if (!settings.isFixedRemuneration) {
			w.num("Förderfähige Betriebsviertelstunden",
				settings.eligibleQuarterHours, "BVh/a", integer);
			w.note(status(
				revs.totalQuarterHours() < settings.eligibleQuarterHours));
		}
		w.num("Viertelstunden >= 85% Leistung",
			revs.quarterHoursAbove85(), "Vh/a", integer);
		w.note("Qualitätskriterium Flexibilitätsbetrieb (>= 4000 Vh/a): "
			+ status(revs.quarterHoursAbove85() >= 4000));

		w.section("Laufzeiten");
		var flags = runtime.runFlags();
		int fullLoadHours = 0;
		int operatingHours = 0;
		for (int h = 0; h < flags.length; h++) {
			if (flags[h]) {
				fullLoadHours++;
			}
			if (runtime.isOperating(h)) {
				operatingHours++;
			}
		}
		w.num("Volllaststunden", fullLoadHours, "h/a", integer);
		w.num("Betriebsstunden (inkl. Rampen)", operatingHours, "h/a", integer);
		var starts = Starts.of(result);
		w.num("Tägliche BHKW-Start-Stops", starts.daily(), "1/d");
		w.num("Mindestdauerunterschreitungen", starts.tooShort(), "", integer);

		w.section("Energie");
		w.num("Biogasproduktion",
			Stats.sum(runtime.biogasProfile().volume()), "m³/a");
		w.num("Erzeugter Strom (brutto)",
			runtime.generatedElectricity(), "kWh/a");
		w.num("Eingespeister Strom", revs.feedInElectricity(), "kWh/a");
		w.num("Bemessungsleistung", runtime.ratedPower(), "kW");
		w.note("erzeugter Strom / 8760 h");
		if (settings.maxRatedPower != null) {
			w.num("Höchstbemessungsleistung", settings.maxRatedPower, "kW");
			w.note(runtime.ratedPower() > settings.maxRatedPower
				? "überschritten"
				: "eingehalten");
		}
		w.num("Jährliche erzeugte Wärmemenge", revs.totalGeneratedHeat(),
			"kWh/a");
		w.note("nach Abzug der Wärmeverluste");

		w.section("Erlöse");
		w.num(settings.isFixedRemuneration
				? "Einspeisevergütung"
				: "Marktprämie",
			revs.feedInFundingSum(), "EUR/a");
		w.num("Börseneinnahmen", revs.spotMarketRevenuesSum(), "EUR/a");
		w.num("Erlöse zum Monatsmarktwert", revs.marketRevenuesSum(), "EUR/a");
		w.note("Referenz für die Strommehrerlöse");
		double netPlus = revs.feedInElectricity() > 0
			? (100 - settings.directMarketerShare)
			* (revs.spotMarketRevenuesSum() - revs.marketRevenuesSum())
			/ revs.feedInElectricity()
			: 0;
		w.num("Nettomehrerlöse", netPlus, "ct/kWh");
		w.note("(Börseneinnahmen - Erlöse zum Monatsmarktwert) "
			+ "* (100 - Direktvermarkteranteil) / eingespeister Strom");

		w.finish();
	}

	private static String status(boolean kept) {
		return kept ? "eingehalten" : "nicht eingehalten";
	}

	/// The CHP starts per day and the number of runs that are shorter than the
	/// minimum runtime of the plant, counted from the run flags in the same
	/// way as on the overview page of the result editor.
	private record Starts(double daily, int tooShort) {

		static Starts of(BiogasResult r) {
			int minPhase = r.plant().minimumRuntime;
			boolean before = false;
			int starts = 0;
			int phase = 0;
			int tooShort = 0;
			for (var next : r.runtime().runFlags()) {
				if (next) {
					if (!before) {
						starts++;
					}
					phase++;
				} else {
					if (before && phase < minPhase) {
						tooShort++;
					}
					phase = 0;
				}
				before = next;
			}
			return new Starts(starts / 365.0, tooShort);
		}
	}
}
