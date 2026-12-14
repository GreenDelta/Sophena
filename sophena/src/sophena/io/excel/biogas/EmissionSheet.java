package sophena.io.excel.biogas;

import org.apache.poi.ss.usermodel.Sheet;

import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.SubstrateInput;
import sophena.model.Fuel;

/// Writes the values that are used when the plant is integrated in a project:
/// the fuel input from the substrates with the energy-weighted emission and
/// primary energy factors (see `SubstrateInput`), the generated electricity
/// and heat, and the factors of the electricity fuels of the plant.
class EmissionSheet {

	private final BiogasResult result;
	private final TableWriter w;

	EmissionSheet(Sheet sheet, Styles styles, BiogasResult result) {
		this.result = result;
		this.w = new TableWriter(sheet, styles);
	}

	void write() {
		var input = SubstrateInput.of(result.plant());

		w.header("Größe", "Wert", "Einheit", "Hinweis");

		w.section("Brennstoffeinsatz (Substrate)");
		w.num("Substratmenge", input.mass(), "t/a");
		w.num("Brennstoffenergie", input.fuelEnergy(), "kWh/a");
		w.note("Energiegehalt des Methans aus den Substraten");
		w.num("CO2-Emissionsfaktor der Substrate",
			input.co2Factor(), "g CO2 eq./kWh");
		w.note("energiegewichteter Mittelwert");
		w.num("Primärenergiefaktor der Substrate",
			input.primaryEnergyFactor(), "", w.styles.factor());
		w.note("energiegewichteter Mittelwert");

		w.section("Erzeugung");
		w.num("Erzeugter Strom (brutto)",
			result.runtime().generatedElectricity(), "kWh/a");
		w.num("Eingespeister Strom", result.revenues().feedInElectricity(),
			"kWh/a");
		w.num("Erzeugte Wärme (nach Wärmeverlusten)",
			result.revenues().totalGeneratedHeat(), "kWh/a");

		fuelInfo("Erzeugter Strom", result.plant().producedElectricity);
		fuelInfo("Verbrauchter Strom (Eigenbedarf)",
			result.plant().settings.demandElectricityMix);

		w.finish();
	}

	private void fuelInfo(String title, Fuel fuel) {
		if (fuel == null)
			return;
		w.section(title + ": " + fuel.name);
		w.num("CO2-Emissionsfaktor", fuel.co2Emissions, "g CO2 eq./kWh");
		w.num("Primärenergiefaktor", fuel.primaryEnergyFactor, "",
			w.styles.factor());
	}
}
