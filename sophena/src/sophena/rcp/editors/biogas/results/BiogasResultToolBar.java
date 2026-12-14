package sophena.rcp.editors.biogas.results;

import org.eclipse.jface.action.IToolBarManager;
import org.eclipse.ui.part.EditorActionBarContributor;
import org.openlca.commons.Strings;

import sophena.io.excel.biogas.BiogasResultExport;
import sophena.rcp.app.App;
import sophena.rcp.app.Icon;
import sophena.rcp.utils.Actions;
import sophena.rcp.utils.Editors;
import sophena.rcp.utils.FileChooser;
import sophena.rcp.utils.Popup;

/// The toolbar of the biogas result editor with the Excel export of the
/// result.
public class BiogasResultToolBar extends EditorActionBarContributor {

	@Override
	public void contributeToToolBar(IToolBarManager toolbar) {
		var export = Actions.create("Nach Excel exportieren",
			Icon.EXCEL_16.des(), this::excelExport);
		toolbar.add(export);
	}

	private void excelExport() {
		if (!(Editors.getActive() instanceof BiogasResultEditor editor))
			return;
		var result = editor.result();
		if (result == null)
			return;
		var name = Strings.isBlank(result.plant().name)
			? "Biogasanlage"
			: result.plant().name;
		var file = FileChooser.save(name + ".xlsx", "*.xlsx");
		if (file == null)
			return;
		var export = new BiogasResultExport(result, file);
		App.run("Exportiere Ergebnisse ...", export, () -> {
			if (export.error() != null) {
				Popup.error("Der Export ist fehlgeschlagen: "
					+ export.error().getMessage());
			} else {
				Popup.info("Ergebnisse wurden exportiert");
			}
		});
	}
}
