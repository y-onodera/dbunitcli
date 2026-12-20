package yo.dbunitcli.application.option;

import yo.dbunitcli.Strings;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.JdbcDto;
import yo.dbunitcli.resource.FileResources;
import yo.dbunitcli.resource.jdbc.DatabaseConnectionLoader;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Properties;

public record JdbcOption(
        String prefix
        , String jdbcProperties
        , String jdbcUrl
        , String jdbcUser
        , String jdbcPass
) implements Option {


    public JdbcOption(final String prefix) {
        this(prefix, new JdbcDto());
    }

    public JdbcOption(final String prefix, final JdbcDto dto) {
        this(prefix
                , dto.getJdbcProperties()
                , dto.getJdbcUrl()
                , dto.getJdbcUser()
                , dto.getJdbcPass());
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        return new ParametersBuilder(this.getPrefix())
                .putFile("-jdbcProperties", this.jdbcProperties, BaseDir.JDBC)
                .put("-jdbcUrl", this.jdbcUrl)
                .put("-jdbcUser", this.jdbcUser)
                .put("-jdbcPass", this.jdbcPass);
    }

    /**
     * 接続先のurlは-jdbcUrlか、-jdbcPropertiesのファイルに書いたurlで決まる
     */
    @Override
    public List<Violation> validate() {
        final List<Violation> fileNotFound = this.validateFileExists("-jdbcProperties", this.jdbcProperties, BaseDir.JDBC);
        if (Strings.isNotEmpty(this.jdbcUrl) || !fileNotFound.isEmpty()) {
            return fileNotFound;
        }
        if (Strings.isEmpty(this.jdbcProperties)) {
            return this.validateRequiredEither("-jdbcUrl", this.jdbcUrl, "-jdbcProperties", this.jdbcProperties);
        }
        if (this.alreadyChecked("jdbcPropertiesUrl", "-jdbcProperties", this.jdbcProperties)) {
            return List.of();
        }
        try {
            if (this.loadJdbcTemplate().get("url") == null) {
                return this.invalidValue("-jdbcProperties", "url is not defined in '" + this.jdbcProperties + "'");
            }
            return List.of();
        } catch (final IOException ex) {
            return this.invalidValue("-jdbcProperties", ex.getMessage());
        }
    }

    public DatabaseConnectionLoader getDatabaseConnectionLoader() {
        try {
            return new DatabaseConnectionLoader(this.loadJdbcTemplate());
        } catch (final IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
    }

    public Properties loadJdbcTemplate() throws IOException {
        final Properties jdbcProp = new Properties();
        if (Strings.isNotEmpty(this.jdbcProperties)) {
            // 閉じないとWindowsでファイルがロックされたままになる
            try (final FileInputStream input = new FileInputStream(FileResources.searchJdbc(this.jdbcProperties))) {
                jdbcProp.load(input);
            }
        }
        if (Strings.isNotEmpty(this.jdbcUrl)) {
            jdbcProp.put("url", this.jdbcUrl);
        }
        if (Strings.isNotEmpty(this.jdbcUser)) {
            jdbcProp.put("user", this.jdbcUser);
        }
        if (Strings.isNotEmpty(this.jdbcPass)) {
            jdbcProp.put("pass", this.jdbcPass);
        }
        return jdbcProp;
    }

}
