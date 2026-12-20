package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.util.List;

class ParameterizeValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Parameterize();
    }

    @Test
    void cmdIsRequired() {
        this.assertViolation("Missing required option: '-cmd=<cmd>'");
    }

    @Test
    void cmdMustBeCommandNameExceptScaffold() {
        this.assertViolations(List.of(invalid("-cmd"
                                , "expected one of [compare, convert, generate, parameterize, run] but was 'Convert'"))
                , "-cmd=Convert");
        this.assertViolation(invalid("-cmd"
                        , "expected one of [compare, convert, generate, parameterize, run] but was 'scaffold'")
                , "-cmd=scaffold");
    }

    @Test
    void cmdContainingTemplateVarIsNotChecked() {
        this.assertViolation(invalid("-parallel", "must be 1 or more but was '0'"), "-cmd=$cmd$", "-parallel=0");
    }

    @Test
    void cmdParamAndTemplateAreExclusive() {
        this.assertViolations(List.of(
                        "Error: -cmdParam=<cmdParam>, -template=<template> are mutually exclusive (specify only one)"
                        , notFound("-template", "nothing.txt"))
                , "-cmd=convert", "-cmdParam=param", "-template=nothing.txt");
    }

    @Test
    void flagsAndParallel() {
        this.assertViolations(List.of(notBoolean("-ignoreFail", "a")
                        , notBoolean("-parameterize", "b")
                        , invalid("-parallel", "'c' is not an int"))
                , "-cmd=convert", "-ignoreFail=a", "-parameterize=b", "-parallel=c");
    }

    @Test
    void paramDataSetAndTemplateRenderOptions() {
        this.assertViolations(List.of(notFound("-param.src", "nothing.csv")
                        , invalid("-template.templateVarStart", "expected a single character but was '${'"))
                , "-cmd=convert", "-param.srcType=csv", "-param.src=nothing.csv", "-template.templateVarStart=${");
    }
}
