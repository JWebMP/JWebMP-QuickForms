package com.jwebmp.plugins.quickforms;

import com.guicedee.client.services.config.IGuiceScanModuleExclusions;
import com.jwebmp.plugins.quickforms.annotations.*;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebForm;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebFormGroup;
import com.jwebmp.plugins.quickforms.annotations.search.Mask;
import com.jwebmp.plugins.quickforms.annotations.search.Searchable;
import com.jwebmp.plugins.quickforms.annotations.states.WebIgnore;
import com.jwebmp.plugins.quickforms.annotations.states.WebReadOnlyPlainText;
import com.jwebmp.plugins.quickforms.annotations.wizard.WizardForm;
import com.jwebmp.plugins.quickforms.implementations.QuickFormsExclusionsModule;
import com.jwebmp.plugins.quickforms.services.IAnnotationFieldHandler;
import org.junit.jupiter.api.Test;

import java.lang.module.ModuleDescriptor;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Failure modes: unsupported field types, unsupported annotations, missing annotations, conflicting annotations and
 * invalid constraints must fail the build with a message that names the field.
 */
class QuickFormsNegativeTest {
    private static <T extends Throwable> T failure(Class<T> type, Object annotated) {
        return assertThrows(type, () -> new QuickForms<>(annotated).build());
    }

    private static void assertMentions(Throwable failure, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(failure.getMessage().contains(fragment), () -> "[" + fragment + "] not in: " + failure.getMessage());
        }
    }

    // -- missing object / missing annotations ----------------------------------------------------------------------

    @Test
    void anObjectIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> new QuickForms<>(null));
        assertThrows(IllegalArgumentException.class, () -> new QuickForms<>(new Object()).setObject(null));
        QuickForms<?> empty = new Empty();
        assertThrows(IllegalStateException.class, empty::build);
        assertThrows(IllegalStateException.class, empty::getModelName);
    }

    static class Empty extends QuickForms<Empty> {}

    static class NothingAnnotated {
        String a = "a";
        int b;
    }

    @Test
    void anObjectWithNoRenderableFieldFailsInsteadOfRenderingAnEmptyForm() {
        IllegalStateException failure = failure(IllegalStateException.class, new NothingAnnotated());
        assertMentions(failure, "NothingAnnotated", "no renderable fields", "setRenderDefaults");
        // the same object renders once defaults are enabled
        assertDoesNotThrow(() -> new QuickForms<>(new NothingAnnotated()).setRenderDefaults(true).build());
        assertMentions(failure(IllegalStateException.class, new Object()), "no renderable fields");
    }

    static class AllIgnored {
        @WebIgnore
        @TextField
        String hidden;
    }

    @Test
    void ignoringEveryFieldLeavesNothingToRender() {
        assertMentions(failure(IllegalStateException.class, new AllIgnored()), "no renderable fields");
    }

    // -- unsupported field types --------------------------------------------------------------------------------------

    static class NumberOnString {
        @NumberField
        String age;
    }

    static class TextOnInt {
        @TextField
        int age;
    }

    static class DecimalOnBoolean {
        @DecimalField
        boolean flag;
    }

    static class CheckboxOnString {
        @CheckboxField
        String flag;
    }

    static class DateOnJavaUtilDate {
        @DatePickerField
        Date when;
    }

    static class DateOnWrongJavaTimeType {
        @DatePickerField
        java.time.LocalDateTime when;
    }

    static class SelectOnString {
        @SelectField
        String choice;
    }

    static class SelectOnListOfStrings {
        @SelectField(multiple = true)
        List<String> choices;
    }

    static class ColorOnInt {
        @ColorField
        int colour;
    }

    @Test
    void annotationsOnUnsupportedFieldTypesFailWithTheFieldAndTypeNamed() {
        assertMentions(failure(UnsupportedOperationException.class, new NumberOnString()), "NumberOnString.age",
                "@NumberField", "java.lang.String", "@WebIgnore");
        assertMentions(failure(UnsupportedOperationException.class, new TextOnInt()), "TextOnInt.age", "@TextField",
                "int");
        assertMentions(failure(UnsupportedOperationException.class, new DecimalOnBoolean()), "@DecimalField", "boolean");
        assertMentions(failure(UnsupportedOperationException.class, new CheckboxOnString()), "@CheckboxField");
        assertMentions(failure(UnsupportedOperationException.class, new DateOnJavaUtilDate()), "@DatePickerField",
                "java.util.Date", "java.time");
        assertMentions(failure(UnsupportedOperationException.class, new DateOnWrongJavaTimeType()),
                "@DatePickerField", "LocalDateTime");
        assertMentions(failure(UnsupportedOperationException.class, new SelectOnString()), "@SelectField",
                "enum");
        assertMentions(failure(UnsupportedOperationException.class, new SelectOnListOfStrings()), "@SelectField");
        assertMentions(failure(UnsupportedOperationException.class, new ColorOnInt()), "@ColorField");
    }

    static class UnsupportedTypeWithDefaults {
        Map<String, String> settings;
    }

    @Test
    void unsupportedTypesFailForDefaultRenderingToo() {
        UnsupportedOperationException failure = assertThrows(UnsupportedOperationException.class,
                () -> new QuickForms<>(new UnsupportedTypeWithDefaults()).setRenderDefaults(true).build());
        assertMentions(failure, "UnsupportedTypeWithDefaults.settings", "default rendering", "java.util.Map");
    }

    // -- unsupported annotations -------------------------------------------------------------------------------------

    static class WithRadio {
        @RadioField(group = "g")
        String choice;
    }

    static class WithFile {
        @FileField
        String upload;
    }

    static class WithSearch {
        @SearchField(group = "g")
        String term;
    }

    static class WithSearchable {
        @TextField
        @Searchable
        String term;
    }

    static class WithMask {
        @TextField
        @Mask
        String pin;
    }

    static class WithPlainText {
        @TextField
        @WebReadOnlyPlainText
        String shown;
    }

    static class ConfirmPassword {
        @PasswordField(isConfirmPassword = true)
        String confirm;
    }

    static class SwitchWithText {
        @SwitchField(onText = "Yes")
        boolean active;
    }

    @WizardForm(formName = "wizard")
    static class AWizard {
        @TextField
        String a;
    }

    @WebFormGroup
    static class AGroup {
        @TextField
        String a;
    }

    @Test
    void vocabularyThatBootstrapFiveQuickFormsDoesNotRenderIsRejectedExplicitly() {
        assertMentions(failure(UnsupportedOperationException.class, new WithRadio()), "@RadioField", "WithRadio.choice");
        assertMentions(failure(UnsupportedOperationException.class, new WithFile()), "@FileField");
        assertMentions(failure(UnsupportedOperationException.class, new WithSearch()), "@SearchField");
        assertMentions(failure(UnsupportedOperationException.class, new WithSearchable()), "@Searchable");
        assertMentions(failure(UnsupportedOperationException.class, new WithMask()), "@Mask");
        assertMentions(failure(UnsupportedOperationException.class, new WithPlainText()), "@WebReadOnlyPlainText");
        assertMentions(failure(UnsupportedOperationException.class, new ConfirmPassword()), "isConfirmPassword");
        assertMentions(failure(UnsupportedOperationException.class, new SwitchWithText()), "onText/offText");
        assertMentions(failure(UnsupportedOperationException.class, new AWizard()), "@WizardForm", "AWizard");
        assertMentions(failure(UnsupportedOperationException.class, new AGroup()), "@WebFormGroup");
    }

    // -- conflicting / misplaced annotations -------------------------------------------------------------------------

    static class Conflicting {
        @TextField
        @NumberField
        int both;
    }

    static class EndWithoutStart {
        @TextField
        @WebFormEndRow
        String a;
    }

    static class StartOnIgnoredKind {
        @WebFormStartRow
        String lonely;
        @TextField
        String ok;
    }

    @Test
    void conflictingAndMisplacedAnnotationsAreRejected() {
        assertMentions(failure(IllegalStateException.class, new Conflicting()), "Conflicting.both", "@TextField",
                "@NumberField");
        assertMentions(failure(IllegalStateException.class, new EndWithoutStart()), "@WebFormEndRow", "no open row");
        assertMentions(failure(IllegalStateException.class, new StartOnIgnoredKind()), "@WebFormStartRow",
                "StartOnIgnoredKind.lonely");
    }

    // -- invalid constraints -----------------------------------------------------------------------------------------

    static class MinGreaterThanMax {
        @TextField(minLength = 10, maxLength = 5)
        String a;
    }

    static class NegativeMin {
        @TextField(minLength = -1)
        String a;
    }

    static class NegativeMax {
        @TextAreaField(maxLength = -7)
        String a;
    }

    static class BadRegex {
        @TextField(regex = "([unclosed")
        String a;
    }

    static class InvertedRange {
        @NumberField(minimumValue = 10, maximumValue = 9)
        int a;
    }

    static class InvertedDecimalRange {
        @DecimalField(minimumValue = 2.5d, maximumValue = -1d)
        double a;
    }

    static class NegativeStep {
        @NumberField(step = -1d)
        int a;
    }

    static class NanStep {
        @DecimalField(step = Double.NaN)
        double a;
    }

    static class RegexOnNumber {
        @NumberField(regex = "\\d+")
        int a;
    }

    static class RegexBindOnDate {
        @DatePickerField(regexBind = "x")
        LocalDate a;
    }

    static class MultipleOnScalar {
        @SelectField(multiple = true)
        Level a;
    }

    static class ScalarOnCollection {
        @SelectField
        List<Level> a;
    }

    enum Level {
        LOW, HIGH
    }

    @WebForm(name = "bad name")
    static class BadFormName {
        @TextField
        String a;
    }

    @WebForm(name = "9lives")
    static class NumericFormName {
        @TextField
        String a;
    }

    @Test
    void invalidConstraintsFailTheBuildWithTheFieldNamed() {
        assertMentions(failure(IllegalArgumentException.class, new MinGreaterThanMax()), "minLength 10",
                "maxLength 5", "MinGreaterThanMax.a");
        assertMentions(failure(IllegalArgumentException.class, new NegativeMin()), "minLength", "negative");
        assertMentions(failure(IllegalArgumentException.class, new NegativeMax()), "maxLength", "negative");
        assertMentions(failure(IllegalArgumentException.class, new BadRegex()), "BadRegex.a", "regular expression");
        assertMentions(failure(IllegalArgumentException.class, new InvertedRange()), "InvertedRange.a", "10", "9");
        assertMentions(failure(IllegalArgumentException.class, new InvertedDecimalRange()), "@DecimalField");
        assertMentions(failure(IllegalArgumentException.class, new NegativeStep()), "step");
        assertMentions(failure(IllegalArgumentException.class, new NanStep()), "step");
        assertMentions(failure(IllegalArgumentException.class, new MultipleOnScalar()), "multiple", "Level");
        assertMentions(failure(IllegalArgumentException.class, new ScalarOnCollection()), "multiple = true");
        assertMentions(failure(IllegalArgumentException.class, new BadFormName()), "bad name");
        assertMentions(failure(IllegalArgumentException.class, new NumericFormName()), "9lives");
    }

    @Test
    void patternsOnControlsThatCannotHaveOneAreRejected() {
        assertMentions(failure(UnsupportedOperationException.class, new RegexOnNumber()), "regex", "RegexOnNumber.a");
        assertMentions(failure(UnsupportedOperationException.class, new RegexBindOnDate()), "regexBind");
    }

    @Test
    void anInvalidBuildLeavesTheFormUnbuiltAndRepeatsTheFailure() {
        QuickForms<?> forms = new QuickForms<>(new MinGreaterThanMax());
        assertThrows(IllegalArgumentException.class, forms::build);
        assertThrows(IllegalArgumentException.class, forms::build);
        // configuration is still open after a failed build, so it can be corrected
        assertDoesNotThrow(() -> forms.setObject(new MixedOk()));
        assertDoesNotThrow(forms::build);
    }

    static class MixedOk {
        @TextField
        String a;
    }

    // -- template name collisions --------------------------------------------------------------------------------------

    @WebForm(name = "customer")
    static class Customer {
        @TextField
        String a;
    }

    @WebForm(name = "ngNameClash")
    static class FieldNamedLikeTheModel {
        @TextField(required = true)
        @ErrorMessages
        String fieldNamedLikeTheModel;
    }

    @Test
    void namesThatWouldShadowAngularTemplateVariablesAreRejected() {
        // the form reference #customer would shadow the model "customer"
        assertMentions(failure(IllegalStateException.class, new Customer()), "customer", "shadow");
        assertDoesNotThrow(() -> new QuickForms<>(new Customer()).setModelName("model").build());
        // a field referenced by @ErrorMessages must not be named like the model
        assertMentions(failure(IllegalStateException.class, new FieldNamedLikeTheModel()), "@ErrorMessages",
                "fieldNamedLikeTheModel");
    }

    @Test
    void modelNamesMustBeIdentifiers() {
        QuickForms<?> forms = new QuickForms<>(new MixedOk());
        for (String bad : new String[] {null, "", "1abc", "has space", "a-b", "a.b"}) {
            assertThrows(IllegalArgumentException.class, () -> forms.setModelName(bad), String.valueOf(bad));
        }
        assertSame(forms, forms.setModelName("$ok_1"));
    }

    @Test
    void handlersNeedAnAnnotationType() {
        QuickForms<?> forms = new QuickForms<>(new MixedOk());
        assertThrows(IllegalArgumentException.class, () -> forms.addFieldHandler(null));
        IAnnotationFieldHandler<TextField> nameless = new IAnnotationFieldHandler<>() {
            @Override
            public Class<TextField> annotationType() {
                return null;
            }

            @Override
            public com.jwebmp.core.base.interfaces.IComponentHierarchyBase<?, ?> buildField(QuickForms<?> form,
                    java.lang.reflect.Field field, TextField annotation) {
                return null;
            }
        };
        assertThrows(IllegalArgumentException.class, () -> forms.addFieldHandler(nameless));
    }

    @Test
    void aHandlerThatReturnsNothingFailsTheBuild() {
        IAnnotationFieldHandler<TextField> returnsNull = new IAnnotationFieldHandler<>() {
            @Override
            public Class<TextField> annotationType() {
                return TextField.class;
            }

            @Override
            public com.jwebmp.core.base.interfaces.IComponentHierarchyBase<?, ?> buildField(QuickForms<?> form,
                    java.lang.reflect.Field field, TextField annotation) {
                return null;
            }
        };
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new QuickForms<>(new MixedOk()).addFieldHandler(returnsNull).build());
        assertMentions(failure, "@TextField", "MixedOk.a");
    }

    // -- module shape ---------------------------------------------------------------------------------------------------

    @Test
    void theModuleDeclaresItsServicesAndExportsForJpms() {
        Module module = QuickForms.class.getModule();
        assertTrue(module.isNamed(), "must be exercised as a named JPMS module");
        ModuleDescriptor descriptor = module.getDescriptor();
        assertEquals("com.jwebmp.plugins.quickforms", descriptor.name());
        assertEquals(Set.of("com.jwebmp.plugins.quickforms", "com.jwebmp.plugins.quickforms.services"),
                descriptor.exports().stream().map(ModuleDescriptor.Exports::source).collect(java.util.stream.Collectors.toSet()));
        assertTrue(descriptor.uses().contains(IAnnotationFieldHandler.class.getName()));
        assertTrue(descriptor.provides().stream().anyMatch(p -> p.service().equals(IGuiceScanModuleExclusions.class.getName())
                && p.providers().contains(QuickFormsExclusionsModule.class.getName())));
        assertTrue(descriptor.requires().stream().anyMatch(r -> r.name().equals("com.jwebmp.plugins.quickforms.annotations")
                && r.modifiers().contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE)));
        assertTrue(descriptor.requires().stream().anyMatch(r -> r.name().equals("com.jwebmp.plugins.bootstrap")
                && r.modifiers().contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE)));
        assertEquals(Set.of("com.jwebmp.plugins.quickforms", "com.jwebmp.plugins.quickforms.annotations"),
                new QuickFormsExclusionsModule().excludeModules());
    }
}
