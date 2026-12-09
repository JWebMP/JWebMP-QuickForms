package com.jwebmp.plugins.quickforms;

import com.jwebmp.core.base.html.DivSimple;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.plugins.bootstrap.forms.BSForm;
import com.jwebmp.plugins.quickforms.annotations.*;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebForm;
import com.jwebmp.plugins.quickforms.annotations.states.WebEditable;
import com.jwebmp.plugins.quickforms.annotations.states.WebField;
import com.jwebmp.plugins.quickforms.annotations.states.WebIgnore;
import com.jwebmp.plugins.quickforms.annotations.states.WebReadOnly;
import com.jwebmp.plugins.quickforms.services.IAnnotationFieldHandler;
import org.junit.jupiter.api.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class QuickFormsRenderingTest {
    static class CustomForms extends QuickForms<CustomForms> {
        CustomForms(Object o) {
            super(o);
        }
    }

    private static String render(Object annotated) {
        return new QuickForms<>(annotated).toString(true);
    }

    private static void assertContains(String markup, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(markup.contains(fragment), () -> "missing [" + fragment + "] in\n" + markup);
        }
    }

    private static void assertAbsent(String markup, String... fragments) {
        for (String fragment : fragments) {
            assertFalse(markup.contains(fragment), () -> "unexpected [" + fragment + "] in\n" + markup);
        }
    }

    @Test
    void fluentSettersReturnTheGenericSelfTypeWithoutCasts() {
        CustomForms forms = new CustomForms(new CustomerForm());
        CustomForms chained = forms.setObject(new CustomerForm())
                .setModelName("customer")
                .setReadOnlyOverride(false)
                .setRenderDefaults(false)
                .addFieldHandler(new RatingHandler());
        assertSame(forms, chained);
    }

    @Test
    void rendersTheAnnotatedSampleAsABootstrapFiveAngularForm() {
        String markup = render(new CustomerForm());

        // form: AngularForm template reference, @WebForm name and classes
        assertContains(markup, "<form #customerNg=\"ngForm\" class=\"needs-validation\" id=\"customerNg\"");
        // header, text with constraints, ngModel binding under the derived model name and a label tied to the control
        assertContains(markup, "<h5 class=\"mt-3\">Customer</h5>");
        assertContains(markup,
                "<label class=\"form-label\" for=\"customerNg_fullName\">Full Name</label>",
                "[(ngModel)]=\"customerForm.fullName\"", "id=\"customerNg_fullName\"", "name=\"fullName\"",
                "maxlength=\"40\"", "minlength=\"2\"", "placeholder=\"Full name\"", "required", "type=\"text\"");
        assertContains(markup, "type=\"email\"", "[(ngModel)]=\"customerForm.email\"");
        // Angular only validates the address when the email attribute is present
        assertContains(markup, " email id=\"customerNg_email\"");
        // number: bounds, decimal with explicit step
        assertContains(markup, "type=\"number\"", "max=\"120\"", "min=\"0\"", "step=\"0.25\"");
        // checkbox and Bootstrap 5 switch
        assertContains(markup, "class=\"form-check mb-3\"", "class=\"form-check-input\"",
                "class=\"form-check mb-3 form-switch\"", "role=\"switch\"",
                "<label class=\"form-check-label\" for=\"customerNg_active\">Active</label>");
        // enum selects: single and multiple, humanised option text, enum names as values
        assertContains(markup, "<select [(ngModel)]=\"customerForm.tier\"", "class=\"form-select\"",
                "<option label=\"Basic\" value=\"BASIC\">Basic</option>",
                "<option label=\"Premium Plus\" value=\"PREMIUM_PLUS\">Premium Plus</option>",
                "multiple name=\"alsoInterestedIn\"");
        assertContains(markup, "type=\"date\"", "<textarea [(ngModel)]=\"customerForm.notes\"", "maxlength=\"500\"");
        assertContains(markup, "type=\"hidden\"");
        // buttons come last; submit is disabled while the AngularForm is invalid
        assertContains(markup, "<button [disabled]=\"customerNg.invalid\" class=\"btn btn-primary\" type=\"submit\">"
                + "Save</button>", "class=\"btn btn-secondary\" type=\"reset\">Reset</button>");
        assertTrue(markup.indexOf("type=\"hidden\"") < markup.indexOf("type=\"submit\""));
        // @WebIgnore, and the BS4 only form-group class are not rendered
        assertAbsent(markup, "internalOnly", "form-group", "aria-describedby");
        assertEquals(markup, render(new CustomerForm()), "equal objects render identically");
    }

    @Test
    void errorMessagesAreRenderedForTheConstraintsThatAreSet() {
        String markup = render(new CustomerForm());
        assertContains(markup, "#fullName=\"ngModel\"", "*ngIf=\"fullName.touched && fullName.invalid\"",
                "*ngIf=\"fullName.errors?.['required']\"", "This field is required",
                "*ngIf=\"fullName.errors?.['minlength']\"", "*ngIf=\"fullName.errors?.['maxlength']\"",
                "text-danger small");
        // a control without @ErrorMessages gets no template reference or messages
        assertEquals(1, markup.split("#fullName=", -1).length - 1);
        assertAbsent(markup, "#email=");
    }

    @Test
    void modelDeclarationIsInitialisedFromTheObjectThroughItsAccessors() {
        QuickForms<?> forms = new QuickForms<>(new CustomerForm());
        assertEquals("customerForm", forms.getModelName());
        assertEquals("customerForm = {\"fullName\":\"Ann \\\"The\\\" Smith\",\"age\":42,\"creditLimit\":10.5,"
                        + "\"newsletter\":true,\"active\":false,\"tier\":\"PREMIUM_PLUS\","
                        + "\"alsoInterestedIn\":[\"BASIC\"],\"birthDate\":\"1980-01-02\",\"reference\":\"r-1\"};",
                forms.renderModelDeclaration());
        assertEquals(42, forms.getModelDefaults().get("age"));
        assertFalse(forms.getModelDefaults().containsKey("email"), "null values are left out");
        assertThrows(UnsupportedOperationException.class, () -> forms.getModelDefaults().put("x", 1));

        QuickForms<?> renamed = new QuickForms<>(new CustomerForm()).setModelName("customer");
        assertTrue(renamed.toString(true).contains("[(ngModel)]=\"customer.age\""));
        assertTrue(renamed.renderModelDeclaration().startsWith("customer = {"));
    }

    @Test
    void renderingIsRepeatableAndTheFormIsBuiltOnce() {
        QuickForms<?> forms = new QuickForms<>(new CustomerForm());
        BSForm<?> first = forms.getForm();
        assertSame(first, forms.build());
        assertSame(first, forms.getForm());
        assertEquals(forms.toString(true), forms.toString(true));
        assertEquals(1, forms.getChildren().size());
    }

    @Test
    void configurationIsRejectedOnceTheFormHasBeenBuilt() {
        QuickForms<?> forms = new QuickForms<>(new CustomerForm());
        forms.build();
        assertThrows(IllegalStateException.class, () -> forms.setModelName("late"));
        assertThrows(IllegalStateException.class, () -> forms.setRenderDefaults(true));
        assertThrows(IllegalStateException.class, () -> forms.setReadOnlyOverride(true));
        assertThrows(IllegalStateException.class, () -> forms.setObject(new CustomerForm()));
        assertThrows(IllegalStateException.class, () -> forms.addFieldHandler(new RatingHandler()));
    }

    // -- read only handling ---------------------------------------------------------------------------------------

    static class ReadOnlyForm {
        @TextField
        private String locked;
        @TextField
        @WebEditable
        private String free;
        @CheckboxField
        private boolean agreed;
        @TextField
        @WebReadOnly(classes = "ro-extra", style = "opacity:.5")
        private String explicit;
        @SelectField
        private Level level;
    }

    enum Level {
        LOW, HIGH
    }

    @Test
    void readOnlyOverrideLocksEveryControlExceptEditableOnes() {
        String markup = new QuickForms<>(new ReadOnlyForm()).setReadOnlyOverride(true).toString(true);
        assertContains(markup, "id=\"readOnlyFormForm_locked\"");
        assertTrue(inputTag(markup, "readOnlyFormForm_locked").contains("readonly"), markup);
        assertFalse(inputTag(markup, "readOnlyFormForm_free").contains("readonly"), "@WebEditable stays editable");
        // checkboxes and selects have no readonly attribute, they are disabled instead
        assertTrue(inputTag(markup, "readOnlyFormForm_agreed").contains("disabled"), markup);
        assertTrue(markup.substring(markup.indexOf("<select")).split(">", 2)[0].contains("disabled"), markup);

        String untouched = render(new ReadOnlyForm());
        assertFalse(inputTag(untouched, "readOnlyFormForm_locked").contains("readonly"));
        // an explicit @WebReadOnly locks the field and adds classes and styles to its group even without the override
        assertTrue(inputTag(untouched, "readOnlyFormForm_explicit").contains("readonly"), untouched);
        assertContains(untouched, "ro-extra", "opacity:.5");
    }

    private static String inputTag(String markup, String id) {
        int at = markup.indexOf("id=\"" + id + "\"");
        assertTrue(at >= 0, () -> "no control " + id + " in\n" + markup);
        int start = markup.lastIndexOf('<', at);
        return markup.substring(start, markup.indexOf('>', at) + 1);
    }

    // -- defaults from the Java type ------------------------------------------------------------------------------

    static class PlainObject {
        String title = "Hello";
        int count = 3;
        long big = 4_000_000_000L;
        double ratio = 0.5d;
        boolean flag;
        Level level = Level.HIGH;
        LocalDate day = LocalDate.of(2030, 12, 31);
        LocalDateTime moment = LocalDateTime.of(2030, 12, 31, 10, 15);
        LocalTime time = LocalTime.of(8, 30);
        static String ignoredStatic = "x";
        transient String ignoredTransient = "y";
        @WebIgnore
        java.util.Map<String, String> unsupportedButIgnored;
    }

    @Test
    void rendersEveryFieldFromItsJavaTypeWhenDefaultsAreEnabled() {
        QuickForms<?> forms = new QuickForms<>(new PlainObject()).setRenderDefaults(true);
        String markup = forms.toString(true);
        assertContains(markup, "[(ngModel)]=\"plainObject.title\"", "type=\"text\"");
        assertTrue(inputTag(markup, "plainObjectForm_count").contains("type=\"number\""), markup);
        assertFalse(inputTag(markup, "plainObjectForm_count").contains("step"), "integers use the default step");
        assertTrue(inputTag(markup, "plainObjectForm_big").contains("type=\"number\""));
        assertTrue(inputTag(markup, "plainObjectForm_ratio").contains("step=\"any\""), "decimals accept any step");
        assertTrue(inputTag(markup, "plainObjectForm_flag").contains("type=\"checkbox\""));
        assertContains(markup, "<select [(ngModel)]=\"plainObject.level\"");
        assertTrue(inputTag(markup, "plainObjectForm_day").contains("type=\"date\""));
        assertTrue(inputTag(markup, "plainObjectForm_moment").contains("type=\"datetime-local\""), markup);
        assertTrue(inputTag(markup, "plainObjectForm_time").contains("type=\"time\""));
        assertAbsent(markup, "ignoredStatic", "ignoredTransient", "unsupportedButIgnored");
        assertEquals("plainObject = {\"title\":\"Hello\",\"count\":3,\"big\":4000000000,\"ratio\":0.5,\"flag\":false,"
                        + "\"level\":\"HIGH\",\"day\":\"2030-12-31\",\"moment\":\"2030-12-31T10:15\","
                        + "\"time\":\"08:30\"};",
                forms.renderModelDeclaration());
    }

    static class MixedObject {
        @TextField
        String annotated;
        String bare = "skipped";
    }

    @Test
    void fieldsWithoutAnnotationsAreSkippedUnlessDefaultsAreEnabled() {
        String annotatedOnly = render(new MixedObject());
        assertContains(annotatedOnly, "annotated");
        assertAbsent(annotatedOnly, "bare");
        assertContains(new QuickForms<>(new MixedObject()).setRenderDefaults(true).toString(true), "annotated", "bare");
    }

    // -- layout ----------------------------------------------------------------------------------------------------

    @WebForm(name = "layout", inline = true, style = "margin:0")
    static class RowForm {
        @WebFormStartRow(classes = "gx-2")
        @TextField
        String first;
        @TextField
        @WebFormEndRow
        @WebField(classes = "extra", style = "width:50%")
        String second;
        @TextField
        String outside;
    }

    @Test
    void startAndEndRowMarkersWrapFieldsInABootstrapRow() {
        String markup = render(new RowForm());
        assertContains(markup, "<div class=\"row g-3 gx-2\">", "row row-cols-lg-auto g-3 align-items-center",
                "margin:0", "col-12");
        int rowStart = markup.indexOf("<div class=\"row g-3 gx-2\">");
        String row = markup.substring(rowStart, markup.indexOf("layout_outside"));
        assertTrue(row.contains("layout_first") && row.contains("layout_second"), markup);
        assertContains(row, "extra", "width:50%");
        // the third field is outside of the closed row and is not a column
        String outside = markup.substring(markup.indexOf("layout_outside") - 120, markup.indexOf("layout_outside"));
        assertFalse(outside.contains("col\""), outside);
    }

    @WebForm(name = "headings")
    static class HeadingForm {
        @HeaderField
        String sectionOne;
        @SubHeaderField(label = "Details", classes = "text-muted")
        String details;
        @LabelField("Standalone caption")
        String caption;
        @TextField
        @LabelField("Custom label")
        String named;
        @ColorField(required = true)
        String favouriteColour;
    }

    @Test
    void headersLabelsAndColourControls() {
        String markup = render(new HeadingForm());
        assertContains(markup, "<h5 class=\"mt-3\">Section One</h5>", "<h6 class=\"mt-2 text-muted\">Details</h6>",
                "Standalone caption", ">Custom label</label>", "type=\"color\"", "form-control-color");
        assertTrue(inputTag(markup, "headings_favouriteColour").contains("required"));
        assertAbsent(markup, "[(ngModel)]=\"headingForm.caption\"");
    }

    // -- constraints -----------------------------------------------------------------------------------------------

    static class ConstraintForm {
        @TextField(regex = "[A-Z]{3}", regexBind = "dynamicPattern", minLength = 3, maxLength = 3)
        String code;
        @NumberField(minimumValue = 5, maximumValue = 5)
        int exact;
        @NumberField(minimumValue = -10)
        int negativeMin;
        @DecimalField(minimumValue = -0.5d, maximumValue = 1.5d)
        BigDecimalHolder decimal;
        @PasswordField(minLength = 8)
        String secret;
        @TelephoneField
        String phone;
        @UrlField(placeholder = "https://")
        String site;
        @TimePickerField(required = true)
        LocalTime at;
        @DateTimePickerField
        LocalDateTime when;
    }

    static class BigDecimalHolder {}

    @Test
    void constraintsMapOntoHtmlAndAngularAttributes() {
        // BigDecimalHolder is not a numeric type: the build must fail naming the field
        UnsupportedOperationException failure =
                assertThrows(UnsupportedOperationException.class, () -> render(new ConstraintForm()));
        assertTrue(failure.getMessage().contains("ConstraintForm.decimal"), failure.getMessage());
    }

    static class ConstraintOk {
        @TextField(regex = "[A-Z]{3}", regexBind = "dynamicPattern", minLength = 3, maxLength = 3)
        String code;
        @NumberField(minimumValue = 5, maximumValue = 5)
        int exact;
        @NumberField(minimumValue = -10)
        int negativeMin;
        @DecimalField(minimumValue = -0.5d, maximumValue = 1.5d)
        java.math.BigDecimal decimal;
        @PasswordField(minLength = 8)
        String secret;
        @TelephoneField
        String phone;
        @UrlField(placeholder = "https://")
        String site;
        @TimePickerField(required = true)
        LocalTime at;
        @DateTimePickerField
        LocalDateTime when;
    }

    @Test
    void boundaryConstraintsAreAcceptedAndRendered() {
        String markup = render(new ConstraintOk());
        String code = inputTag(markup, "constraintOkForm_code");
        assertContains(code, "pattern=\"[A-Z]{3}\"", "[pattern]=\"dynamicPattern\"", "minlength=\"3\"", "maxlength=\"3\"");
        String exact = inputTag(markup, "constraintOkForm_exact");
        assertContains(exact, "min=\"5\"", "max=\"5\"");
        String negative = inputTag(markup, "constraintOkForm_negativeMin");
        assertContains(negative, "min=\"-10\"");
        assertFalse(negative.contains("max="), negative);
        String decimal = inputTag(markup, "constraintOkForm_decimal");
        assertContains(decimal, "min=\"-0.5\"", "max=\"1.5\"", "step=\"any\"");
        assertContains(inputTag(markup, "constraintOkForm_secret"), "type=\"password\"", "minlength=\"8\"");
        assertContains(inputTag(markup, "constraintOkForm_phone"), "type=\"tel\"");
        assertContains(inputTag(markup, "constraintOkForm_site"), "type=\"url\"", "placeholder=\"https://\"");
        assertContains(inputTag(markup, "constraintOkForm_at"), "type=\"time\"", "required");
        assertContains(inputTag(markup, "constraintOkForm_when"), "type=\"datetime-local\"");
    }

    // -- extension handlers ----------------------------------------------------------------------------------------

    @Target(ElementType.FIELD)
    @Retention(RetentionPolicy.RUNTIME)
    @interface Rating {
        int max() default 5;
    }

    static class RatingHandler implements IAnnotationFieldHandler<Rating> {
        @Override
        public Class<Rating> annotationType() {
            return Rating.class;
        }

        @Override
        public IComponentHierarchyBase<?, ?> buildField(QuickForms<?> form, Field field, Rating annotation) {
            DivSimple<?> custom = new DivSimple<>();
            custom.setText("rating " + field.getName() + " of " + annotation.max() + " for " + form.getModelName());
            return custom;
        }
    }

    static class RatedObject {
        @Rating(max = 10)
        int stars;
        @TextField
        String comment;
    }

    @Test
    void registeredHandlersRenderCustomAnnotationsAlongsideBuiltInOnes() {
        String markup = new QuickForms<>(new RatedObject()).addFieldHandler(new RatingHandler()).toString(true);
        assertContains(markup, "rating stars of 10 for ratedObject", "[(ngModel)]=\"ratedObject.comment\"");
    }

    @Test
    void aHandlerOverridesTheBuiltInRenderingOfTheSameAnnotation() {
        IAnnotationFieldHandler<TextField> override = new IAnnotationFieldHandler<>() {
            @Override
            public Class<TextField> annotationType() {
                return TextField.class;
            }

            @Override
            public IComponentHierarchyBase<?, ?> buildField(QuickForms<?> form, Field field, TextField annotation) {
                return new DivSimple<>().setText("overridden " + field.getName());
            }
        };
        String markup = new QuickForms<>(new MixedObject()).addFieldHandler(override).toString(true);
        assertContains(markup, "overridden annotated");
        assertAbsent(markup, "[(ngModel)]");
    }

    @Test
    void customAnnotationsWithoutAHandlerAreIgnoredLikeAnyUnknownAnnotation() {
        // @Rating has no handler and is not a QuickForms annotation: the field is skipped, @TextField is rendered
        String markup = render(new RatedObject());
        assertAbsent(markup, "stars");
        assertContains(markup, "comment");
    }
}
