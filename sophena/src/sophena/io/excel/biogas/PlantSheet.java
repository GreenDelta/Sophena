package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.Sheet;

import sophena.calc.biogas.BiogasPlants;
import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.runtime.BiogasAlgorithm;
import sophena.model.biogas.MarketPriceLimit;

/// Writes the parameters of the biogas plant that are needed to retrace the
/// calculation: the CHP blocks, the gas storage, the operation, the
/// electricity marketing, and the economic parameters.
class PlantSheet {

	private static final String[] MONTHS = {
		"Januar", "Februar", "März", "April", "Mai", "Juni", "Juli",
		"August", "September", "Oktober", "November", "Dezember"
	};

	private final BiogasResult result;
	private final TableWriter w;

	PlantSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.result = result;
		this.w = new TableWriter(sheet, styles);
	}

	void write() {
		w.header("Parameter", "Wert", "Einheit", "Hinweis");
		general();
		chp();
		gasStorage();
		operation();
		marketing();
		economics();
		w.finish();
	}

	private void general() {
		var plant = result.plant();
		w.section("Allgemein");
		w.text("Name", plant.name);
		w.num("Nutzungsdauer", plant.duration, "a", w.styles.integer());
		w.text("Strompreiskurve", plant.electricityPrices != null
			? plant.electricityPrices.name
			: "keine");
		w.text("Berechnungsverfahren der Laufzeiten",
			BiogasAlgorithm.DEFAULT.label());
	}

	private void chp() {
		var plant = result.plant();
		for (var block : plant.boilers) {
			if (block == null || block.boiler == null)
				continue;
			var b = block.boiler;
			w.section("BHKW: " + (b.name != null ? b.name : ""));
			w.num("Elektrische Leistung", b.maxPowerElectric, "kW");
			w.num("Thermische Leistung", b.maxPower, "kW");
			w.num("Elektrischer Wirkungsgrad",
				b.efficiencyRateElectric * 100, "%");
			w.num("Thermischer Wirkungsgrad", b.efficiencyRate * 100, "%");
		}

		var chp = result.chp();
		w.section("BHKW gesamt");
		w.num("Elektrische Leistung", chp.electricPower(), "kW");
		w.num("Thermische Leistung", chp.thermalPower(), "kW");
		w.num("Elektrischer Wirkungsgrad", chp.electricEfficiency() * 100, "%");
		w.note("Mittelwert, gewichtet mit der elektrischen Leistung");
		w.num("Thermischer Wirkungsgrad", chp.thermalEfficiency() * 100, "%");
		w.note("Mittelwert, gewichtet mit der thermischen Leistung");
		w.info("Rampen: in der Stunde vor und nach einem Volllastblock läuft "
			+ "das BHKW mit 1/8 seiner Leistung.");
	}

	private void gasStorage() {
		var plant = result.plant();
		var settings = plant.settings;
		w.section("Gasspeicher");
		w.num("Gasspeichergröße", BiogasPlants.gasStorageSizeOf(plant), "m³");
		if (plant.gasStorageSize == null || plant.gasStorageSize <= 0) {
			w.note("berechnet: maximale Biogasproduktion innerhalb von 24 h");
		}
		w.num("Gasspeicherbefüllungsanteil", plant.gasStorageFillingLevel, "%");
		w.num("Effektive Gasspeichergröße",
			result.runtime().gasStorageSize(), "m³");
		w.note("wird in der Berechnung verwendet");
		w.num("Gasspeichertemperatur", plant.gasStorageTemperature, "°C");
		w.num("Gasspeicherüberdruck", plant.gasStorageOverpressure, "mbar");
		w.num("Volumenkorrekturfaktor",
			result.runtime().biogasProfile().volumeFactor(), "",
			w.styles.factor());
		w.note("Druck, Temperatur und Wasserdampf im Gasspeicher");
		w.num("Methanschlupf", settings.methaneSlip, "%");
		w.note("wird direkt vom erzeugten Biogasvolumen abgezogen");
	}

	private void operation() {
		var plant = result.plant();
		var settings = plant.settings;
		w.section("Betrieb");
		w.num("BHKW-Mindestlaufzeit", plant.minimumRuntime, "h",
			w.styles.integer());
		w.num("Wärmeverluste", settings.heatLoss, "kW");
		w.note("werden in jeder Betriebsstunde von der erzeugten Wärme abgezogen");
		w.num("Fermenterheizungswärme", settings.fermenterHeatShare, "%");
		w.num("Ungenutzte Wärme", settings.unusedHeatShare, "%");
		w.text("Einspeisung", settings.isFullFeedIn
			? "Volleinspeisung"
			: "Überschusseinspeisung");
		w.num("Durchschnittlicher Eigenstrombedarf", settings.avgPowerDemand,
			"kW");
		if (!settings.isFullFeedIn) {
			w.note("wird in jeder Betriebsstunde von der Einspeisung abgezogen");
		}
		w.num("Kabel- und Trafoverluste", settings.transmissionLosses, "%");
		w.num("Strompreis (Bezug)", settings.electricityPrice, "EUR/kWh");
		if (settings.demandElectricityMix != null) {
			w.text("Verbrauchter Strom", settings.demandElectricityMix.name);
		}
	}

	private void marketing() {
		var settings = result.plant().settings;
		w.section("Stromvermarktung");
		if (settings.isFixedRemuneration) {
			w.text("Art der Stromvermarktung", "Festvergütung");
			w.num("Einspeisevergütung", settings.feedInTariff, "ct/kWh");
		} else {
			w.text("Art der Stromvermarktung", "Marktprämienmodell");
			w.num("Anzulegender Wert", settings.marketPremiumValue, "ct/kWh");
			w.text("Keine Marktprämie bei Strompreisen",
				settings.marketPriceLimit != null
					? settings.marketPriceLimit.label()
					: MarketPriceLimit.NONE.label());
			w.num("Förderfähige Betriebsviertelstunden",
				settings.eligibleQuarterHours, "BVh/a", w.styles.integer());
		}

		var mv = settings.marketValue;
		if (mv != null) {
			w.text("Marktwert", mv.name);
			w.text("Marktwert für Marktprämie", settings.useAnnualMarketValue
				? "Jahresmarktwert"
				: "Monatsmarktwert");
			w.num("Jahresmarktwert", mv.value, "ct/kWh");
			for (int m = 1; m <= 12; m++) {
				w.num("Monatsmarktwert " + MONTHS[m - 1],
					mv.monthlyValueOf(m), "ct/kWh");
			}
		} else {
			w.text("Marktwert", "keiner");
		}

		w.num("Direktvermarkteranteil", settings.directMarketerShare, "%");
		w.note("Anteil an den Strommehrerlösen");
		if (settings.maxRatedPower != null) {
			w.num("Höchstbemessungsleistung", settings.maxRatedPower, "kW");
		} else {
			w.text("Höchstbemessungsleistung", "keine");
		}
		w.num("Jährliche Förderungen", settings.annualFunding, "EUR/a");
	}

	private void economics() {
		var plant = result.plant();
		var settings = plant.settings;
		w.section("Wirtschaftliche Parameter");
		w.num("Kapital-Mischzinssatz", settings.interestRate, "%");
		w.num("Gesamtkapitalrentabilität", settings.capitalReturnRate, "%");
		w.num("Jahresüberschusserwartung", settings.expectedAnnualSurplus,
			"EUR/a");
		w.num("Investitionsförderung", settings.funding, "EUR");
		w.num("Mittlerer Stundenlohn", settings.hourlyWage, "EUR/h");
		w.num("Versicherung", settings.insuranceCostsShare, "%");
		w.num("Sonstige Abgaben (Steuern, Pacht, usw.)",
			settings.otherCostsShare, "%");

		w.section("Preisänderungsfaktoren");
		w.num("Investitionen", settings.investmentFactor, "",
			w.styles.factor());
		w.num("Biomasse-Brennstoff", settings.bioFuelFactor, "",
			w.styles.factor());
		w.num("Fossiler Brennstoff", settings.fossilFuelFactor, "",
			w.styles.factor());
		w.num("Strom", settings.electricityFactor, "", w.styles.factor());
		w.num("Lohnkosten und sonstige Kosten", settings.operationFactor, "",
			w.styles.factor());
		w.num("Instandhaltung", settings.maintenanceFactor, "",
			w.styles.factor());
		w.num("Strommehrerlöse", settings.electricityRevenuesFactor, "",
			w.styles.factor());

		if (plant.otherAnnualCosts != null && !plant.otherAnnualCosts.isEmpty()) {
			w.section("Sonstige jährliche Kosten");
			for (var entry : plant.otherAnnualCosts) {
				if (entry == null)
					continue;
				w.num(entry.label, entry.value, "EUR/a");
			}
		}
	}
}
