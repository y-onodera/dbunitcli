package yo.dbunitcli.dataset;

public enum DataSourceType {
    none,
    table,
    sql,
    file,
    dir,
    csv {
        @Override
        public String getExtension() {
            return this.name();
        }
    },
    csvq,
    reg,
    fixed,
    xls {
        @Override
        public String getExtension() {
            return this.name();
        }
    },
    xlsx {
        @Override
        public String getExtension() {
            return this.name();
        }
    };

    public String getExtension() {
        return null;
    }

    /**
     * -headerNameで列名を与えれば、0バイトのファイルも0件のテーブルとして読めるか
     */
    public boolean readsEmptyFileWithHeader() {
        return this == csv || this == reg || this == fixed;
    }

    /**
     * srcのファイルの代わりに未保存の内容（{@link InlineSource}）を読めるか（{@link yo.dbunitcli.dataset.producer.InlineSourceDataSetProducer}を使う形式）
     */
    public boolean supportsInlineSource() {
        return this == table || this == sql || this == csvq;
    }

    /**
     * ソースを並列に読み込めるか（{@link ComparableDataSetProducer#isParallelizableSource()}がtrueのproducerを使う形式）。
     * 画面でparallelを表示するかの判定に使う
     */
    public boolean isParallelizable() {
        // file/dirはソースが常に1つ、noneは読み込まない
        return this != none && this != file && this != dir;
    }
}
