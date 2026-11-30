package sophena.calc.kpi;

import java.util.HashMap;
import java.util.Map;

import sophena.Defaults;
import sophena.calc.ProjectResult;
import sophena.calc.biogas.BiogasResult;
import sophena.calc.biogas.SubstrateInput;
import sophena.calc.simulation.EnergyResult;
import sophena.model.Fuel;
import sophena.model.Producer;
import sophena.model.Project;

/// The CO2 eq. emissions of a project.
public class EmissionResult {

	/// The Carnot efficiency for heat that is exported for the heating of
	/// buildings at a temperature below 150 °C (423.15 K), see RED II, Annex VI,
	/// point 16.
	private static final double CARNOT_EFFICIENCY_HEAT = 0.3546;

	/**
	 * The CO2 emissions related to the use of electricity for generating the
	 * heat.
	 */
	public double electricityEmissions;

	public double electricityCredits;
	public double total;
	public double variantOil;
	public double variantNaturalGas;
	public final Map<Producer, Double> producerEmissions = new HashMap<>();

	public static EmissionResult calculate(ProjectResult result) {
		return result == null || result.energyResult == null
			? new EmissionResult()
			: new Calculator(result).calculate();
	}

	private EmissionResult() {
	}

	private static class Calculator {

		final Project project;
		final ProjectResult result;
		final EnergyResult energyResult;

		Calculator(ProjectResult result) {
			this.project = result.project;
			this.result = result;
			this.energyResult = result.energyResult;
		}

		EmissionResult calculate() {
			double fromUsedElectricity = usedElectricityEmissions();
			double electricityCredits = electricityCredits();
			double total = fromUsedElectricity - electricityCredits;

			var r = new EmissionResult();
			for (var p : energyResult.producers) {

				if (p.biogasPlant != null) {
					var br = result.biogasResults.get(p);
					if (br != null) {
						// only the heat that is used in the heat network is
						// useful heat; the heat for the fermenters is not
						double usefulHeat = Math.max(0,
							energyResult.totalHeat(p) - energyResult.fermenterHeatOf(p));
						var emissions = biogasHeatEmissions(br, usefulHeat);
						r.producerEmissions.put(p, emissions);
						total += emissions;
					}
					continue;
				}

				if (p.fuelSpec == null)
					continue;
				double fuelEnergy = result.fuelUsage.getInKWh(p);
				double fuelEmissions = fuelEnergy * factor(p.fuelSpec.fuel, 0);
				r.producerEmissions.put(p, fuelEmissions);
				total += fuelEmissions;
			}

			r.total = total;
			r.electricityCredits = electricityCredits;
			r.electricityEmissions = fromUsedElectricity;

			double demand = getConsumerHeatDemand();
			r.variantNaturalGas = (demand / 0.95)
				* Defaults.EMISSION_FACTOR_NATURAL_GAS;
			r.variantOil = (demand / 0.92)
				* Defaults.EMISSION_FACTOR_OIL;
			return r;
		}

		/// Returns the emissions of the biogas plant in kg CO2 eq. that are
		/// allocated to the useful heat according to [RED II, Annex VI, point 16](
		/// https://eur-lex.europa.eu/legal-content/EN/TXT/PDF/?uri=CELEX:32018L2001)
		/// (page L 328/151):
		///
		/// ```
		/// E_h = E * C_h * eta_h / (C_el * eta_el + C_h * eta_h)
		/// ```
		///
		/// The thermal efficiency `eta_h` is defined there as the annual
		/// _useful_ heat divided by the annual fuel input, and the electric
		/// efficiency `eta_el` as the annual electricity produced divided by the
		/// annual fuel input. With `C_el = 1`, the fuel input cancels out and we
		/// get:
		///
		/// ```
		/// E_h = E * C_h * Q_useful / (W_el + C_h * Q_useful)
		/// ```
		///
		/// Thus, heat that is produced but not used (e.g. heat that is
		/// dissipated by an emergency cooler or that is used to heat the
		/// fermenters) does not get emissions allocated.
		///
		/// @param result the result of the biogas plant
		/// @param usefulHeat the annual useful heat in kWh that is taken by the
		///        heat network from the plant, without the heat for the
		///        fermenters
		private static double biogasHeatEmissions(
			BiogasResult result, double usefulHeat
		) {
			if (usefulHeat <= 0)
				return 0;
			var input = SubstrateInput.of(result.plant());
			double totalEmissions = input.fuelEnergy() * input.co2Factor() / 1000;
			if (totalEmissions <= 0)
				return 0;
			double electricity = Math.max(0, result.runtime().generatedElectricity());
			double heatExergy = CARNOT_EFFICIENCY_HEAT * usefulHeat;
			return totalEmissions * heatExergy / (electricity + heatExergy);
		}

		/// Collect the emission credits related to generated electricity.
		private double electricityCredits() {
			double credits = 0;
			for (var p : energyResult.producers) {
				if (p.biogasPlant != null)
					continue;
				double generated = GeneratedElectricity.get(p, result);
				if (generated <= 0)
					continue;
				double factor = factor(
					p.producedElectricity, Defaults.EMISSION_FACTOR_ELECTRICITY);
				credits += (factor * generated);
			}
			return credits;
		}

		private double usedElectricityEmissions() {
			if (project.costSettings == null)
				return 0;
			var settings = project.costSettings;
			double used = UsedElectricity.get(
				energyResult.totalProducedHeat, settings);
			double factor = factor(settings.projectElectricityMix,
				Defaults.EMISSION_FACTOR_ELECTRICITY);
			return used * factor;
		}

		/// Returns the emission factor for the given fuel in kg CO2 / kWh, or the
		/// default value when the fuel is `null`.
		private double factor(Fuel f, double defaultVal) {
			return f != null
				? f.co2Emissions / 1000
				: defaultVal;
		}

		private double getConsumerHeatDemand() {
			double totalDemand = 0;
			for (var cr : result.consumerResults) {
				totalDemand += cr.heatDemand;
			}
			return totalDemand;
		}
	}
}
