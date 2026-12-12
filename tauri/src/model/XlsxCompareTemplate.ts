import { isDuplicated } from "../utils/arrayUtils";
import { matchNewColumn } from "./CompareColumns";

// 比較用xlsxテンプレート（データシート2枚＋比較シート）の生成リクエスト（sidecarのXlsxCompareTemplateRequestDto）
export type ColumnPair = { first: string; second: string };

export const EMPTY_PAIR: ColumnPair = { first: "", second: "" };

export type CompareSheet = { sheetName: string; columns: string[] };

export type XlsxCompareTemplateRequest = {
	fileName: string;
	compareSheetName: string;
	first: CompareSheet;
	second: CompareSheet;
	keys: ColumnPair[];
	compares: ColumnPair[];
};

// データセット1つ分の入力: 読み込んだテーブルとその列、シート名
export type DatasetColumns = {
	tableName: string;
	sheetName: string;
	columns: string[];
};

export const EMPTY_DATASET_COLUMNS: DatasetColumns = {
	tableName: "",
	sheetName: "",
	columns: [],
};

export type XlsxCompareTemplateInput = {
	fileName: string;
	compareSheetName: string;
	first: DatasetColumns;
	second: DatasetColumns;
	keys: ColumnPair[];
	// nullならキー以外の全列を同名どうしで比べる（1データセット）
	compares: ColumnPair[] | null;
};

const isFilled = (pair: ColumnPair) => pair.first !== "" && pair.second !== "";

// テーブルを選び直したとき、シート名が未入力か前のテーブル名のままなら新しいテーブル名に合わせる
export function selectTable(
	current: DatasetColumns,
	tableName: string,
): DatasetColumns {
	const followsTable =
		current.sheetName === "" || current.sheetName === current.tableName;
	return {
		tableName,
		sheetName: followsTable ? tableName : current.sheetName,
		columns: [],
	};
}

const matchedSecond = (first: string, secondColumns: string[]) =>
	matchNewColumn(first, secondColumns) ?? "";

// 手で選んだnew側は上書きしない
export function selectFirstColumn(
	pair: ColumnPair,
	first: string,
	secondColumns: string[],
): ColumnPair {
	const followsFirst =
		pair.second === "" ||
		pair.second === matchedSecond(pair.first, secondColumns);
	return {
		first,
		second: followsFirst ? matchedSecond(first, secondColumns) : pair.second,
	};
}

// 選び方は DatasetSettingFields の applySelected にそろえる
export function applySelectedFirstColumns(
	pairs: ColumnPair[],
	index: number,
	selected: string[],
	secondColumns: string[],
): ColumnPair[] {
	const firsts = pairs.map((pair) => pair.first);
	const [head, ...rest] = selected.filter(
		(column) => !isDuplicated(firsts, column, index),
	);
	if (head === undefined) {
		return pairs;
	}
	return [
		...pairs.map((pair, i) =>
			i === index ? selectFirstColumn(pair, head, secondColumns) : pair,
		),
		...rest.map((first) => selectFirstColumn(EMPTY_PAIR, first, secondColumns)),
	];
}

function sameNamePairs(columns: string[], keyColumns: string[]): ColumnPair[] {
	return columns
		.filter((column) => !keyColumns.includes(column))
		.map((column) => ({ first: column, second: column }));
}

// 入力からリクエストを作る。足りない入力はエラーとして投げる（ダイアログのエラー表示に出す）
export function buildCompareTemplateRequest(
	input: XlsxCompareTemplateInput,
): XlsxCompareTemplateRequest {
	if (input.first.columns.length === 0) {
		throw new Error("Load the columns of the old dataset.");
	}
	if (input.second.columns.length === 0) {
		throw new Error("Load the columns of the new dataset.");
	}
	const keys = input.keys.filter(isFilled);
	if (keys.length === 0) {
		throw new Error("Select at least one key column.");
	}
	const compares =
		input.compares?.filter(isFilled) ??
		sameNamePairs(
			input.first.columns,
			keys.map((key) => key.first),
		);
	return {
		fileName: input.fileName,
		compareSheetName: input.compareSheetName,
		first: { sheetName: input.first.sheetName, columns: input.first.columns },
		second: {
			sheetName: input.second.sheetName,
			columns: input.second.columns,
		},
		keys,
		compares,
	};
}
