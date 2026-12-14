import { cleanup } from "@testing-library/react";
import "@testing-library/jest-dom";
import { afterEach, vi } from "vitest";
import type { Environment } from "../context/EnvironmentProvider";
import type { CommandOption } from "../model/CommandOption";
import {
	ParameterList,
	ResourcesSettings,
	WorkspaceContext,
	type WorkspaceResources,
} from "../model/WorkspaceResources";

export function makeMinimalParam(name: string): CommandOption {
	return {
		name,
		value: "",
		attribute: {
			type: "TEXT",
			required: false,
			selectOption: [],
			defaultPath: "WORKSPACE",
		},
		optional: false,
	};
}

export const workspaceResourcesFixture: WorkspaceResources = {
	context: WorkspaceContext.from({
		workspace: "test-workspace",
		datasetBase: "dataset",
		resultBase: "result",
		settingBase: "setting",
		templateBase: "template",
		parameterizeTemplateBase: "option/parameterize/template",
		jdbcBase: "jdbc",
		xlsxSchemaBase: "xlsx",
	}),
	parameterList: ParameterList.from({
		convert: ["convert1", "convert2"],
		compare: ["compare1"],
		generate: ["generate1"],
		run: ["run1"],
		parameterize: ["param1"],
	}),
	resources: ResourcesSettings.from({
		datasetSettings: ["setting1"],
		compareSettings: ["compareKey1"],
		generateSettings: ["unit1"],
		xlsxSchemas: ["schema1"],
		jdbcFiles: ["jdbc1"],
		templateFiles: ["template1"],
		parameterizeTemplateFiles: ["parameterizeTemplate1"],
		sqlFiles: ["query1.sql"],
		tableFiles: ["tables1.txt"],
		csvqFiles: ["csvq1.sql"],
	}),
};

export const environmentFixture: Environment = {
	apiUrl: "http://localhost:8080/",
	workspace: "",
	dataset_base: "",
	result_base: "",
};

// showModal/closeの呼び出しを検証できるようvi.fnで置き換える（mockReset後もこの実装に戻る）
HTMLDialogElement.prototype.showModal = vi.fn(function (
	this: HTMLDialogElement,
) {
	this.setAttribute("open", "");
});
HTMLDialogElement.prototype.close = vi.fn(function (this: HTMLDialogElement) {
	this.removeAttribute("open");
});

// happy-domにはwindow.alertが無く、vi.spyOnできないため空実装を置く
window.alert = () => {};

afterEach(() => {
	cleanup();
	vi.clearAllMocks();
});
