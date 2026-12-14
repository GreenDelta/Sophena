package sophena.rcp.editors.biogas.charts;

import org.eclipse.nebula.visualization.xygraph.dataprovider.CircularBufferDataProvider;
import org.eclipse.nebula.visualization.xygraph.figures.Trace;
import org.eclipse.nebula.visualization.xygraph.figures.XYGraph;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.ui.forms.widgets.Section;

import sophena.calc.biogas.BiogasPlants;
import sophena.calc.biogas.runtime.BiogasRuntimeResult;
import sophena.model.Stats;
import sophena.model.biogas.BiogasPlant;
import sophena.rcp.app.Icon;
import sophena.rcp.charts.Charts;
import sophena.rcp.colors.Colors;
import sophena.rcp.help.H;
import sophena.rcp.help.HelpBox;
import sophena.rcp.utils.Actions;

public class ElectricityChart {

	private final XYGraph graph;
	private final CircularBufferDataProvider defaultData;
	private final CircularBufferDataProvider errorData;
	private final CircularBufferDataProvider runData;
	private final CircularBufferDataProvider warnData;
	private final CircularBufferDataProvider pauseData;

	public ElectricityChart(Composite parent) {
		graph = Charts.initHoursGraph(parent, 250);
		graph.getPrimaryYAxis().setTitle("Strompreis [ct/kWh]");
		defaultData = Charts.dataProvider();
		errorData = Charts.dataProvider();
		runData = Charts.dataProvider();
		warnData = Charts.dataProvider();
		pauseData = Charts.dataProvider();

		// default -> electricity price
		var defaultTrace = Charts.lineTraceOf(
			graph, "default", Colors.getChartBlue(), defaultData);
		defaultTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);

		// error -> runs when it should not
		var errorTrace = Charts.lineTraceOf(
			graph, "error", Colors.getChartRed(), errorData);
		errorTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);

		// run -> runs, and price is ok
		var runTrace = Charts.lineTraceOf(
			graph, "run", Colors.of("#4caf50"), runData);
		runTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);

		// warn -> runs, but price is <= 0
		var warnTrace = Charts.lineTraceOf(
			graph, "warn", Colors.of("#ff9800"), warnData);
		warnTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);

		// pause -> does not run, and it should not
		var pauseTrace = Charts.lineTraceOf(
			graph, "pause", Colors.of("#d3d3d3"), pauseData);
		pauseTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);

		// draw a gray line at y = 0
		var zeros = Charts.dataProvider(new double[Stats.HOURS]);
		var zeroTrace = Charts.lineTraceOf(
			graph, "zeros", Colors.of("#d3d3d3"), zeros);
		zeroTrace.setTraceType(Trace.TraceType.STEP_VERTICALLY);
	}

	/// Adds an info button to the header of the given section that explains
	/// the colors of the chart and how to zoom into it.
	public static void addInfoTo(Section section) {
		var info = Actions.create("Erläuterung", Icon.INFO_16.des(), () ->
			HelpBox.show(section.getText(), H.ElectricityPriceChartInfo));
		Actions.bind(section, info);
	}

	public void setInput(BiogasPlant plant, BiogasRuntimeResult r) {
		var prices = pricesOf(plant);
		var max = Stats.max(prices);
		if (max == 0) {
			max = 50;
		}
		var min = Stats.min(prices);

		double[] defaultVals = new double[Stats.HOURS];
		double[] errorVals = new double[Stats.HOURS];
		double[] runVals = new double[Stats.HOURS];
		double[] warnVals = new double[Stats.HOURS];
		double[] pauseVals = new double[Stats.HOURS];

		for (int h = 0; h < Stats.HOURS; h++) {
			boolean isRunning = r.runFlags()[h];
			boolean isBreak = !BiogasPlants.isFeedInAllowed(plant, h);
			double price = prices[h];

			defaultVals[h] = !isRunning && !isBreak ? price : 0;
			errorVals[h] = isRunning && isBreak ? price : 0;
			runVals[h] = isRunning && !isBreak && price > 0 ? price : 0;
			warnVals[h] = isRunning && !isBreak && price <= 0 ? price : 0;
			pauseVals[h] = isBreak && !isRunning ? price : 0;
		}

		defaultData.setCurrentYDataArray(defaultVals);
		errorData.setCurrentYDataArray(errorVals);
		runData.setCurrentYDataArray(runVals);
		warnData.setCurrentYDataArray(warnVals);
		pauseData.setCurrentYDataArray(pauseVals);

		graph.getPrimaryYAxis().setRange(min, max);
	}

	private double[] pricesOf(BiogasPlant plant) {
		if (plant == null
			|| plant.electricityPrices == null
			|| plant.electricityPrices.values == null)
			return new double[Stats.HOURS];
		return plant.electricityPrices.values;
	}
}
