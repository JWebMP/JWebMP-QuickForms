package com.jwebmp.plugins.quickforms;

import com.jwebmp.angular.forms.enumerations.InputErrorValidations;
import com.jwebmp.core.base.html.DivSimple;
import com.jwebmp.core.base.html.H5;
import com.jwebmp.core.base.html.H6;
import com.jwebmp.core.base.html.Input;
import com.jwebmp.core.base.html.attributes.InputTypes;
import com.jwebmp.core.base.html.Option;
import com.jwebmp.core.base.html.inputs.InputCheckBoxType;
import com.jwebmp.core.base.html.inputs.InputColourType;
import com.jwebmp.core.base.html.inputs.InputDateTimeType;
import com.jwebmp.core.base.html.inputs.InputDateType;
import com.jwebmp.core.base.html.inputs.InputEmailType;
import com.jwebmp.core.base.html.inputs.InputHiddenType;
import com.jwebmp.core.base.html.inputs.InputNumberType;
import com.jwebmp.core.base.html.inputs.InputPasswordType;
import com.jwebmp.core.base.html.inputs.InputSelectType;
import com.jwebmp.core.base.html.inputs.InputTelephoneType;
import com.jwebmp.core.base.html.inputs.InputTextAreaType;
import com.jwebmp.core.base.html.inputs.InputTextType;
import com.jwebmp.core.base.html.inputs.InputTimeType;
import com.jwebmp.core.base.html.inputs.InputUrlType;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.plugins.bootstrap.buttons.BSButton;
import com.jwebmp.plugins.bootstrap.buttons.BSButtonOptions;
import com.jwebmp.plugins.bootstrap.buttons.checkbox.BSCheckBoxGroup;
import com.jwebmp.plugins.bootstrap.forms.BSForm;
import com.jwebmp.plugins.bootstrap.forms.BSFormLabel;
import com.jwebmp.plugins.bootstrap.forms.groups.BSFormGroup;
import com.jwebmp.plugins.bootstrap.forms.groups.enumerations.BSFormGroupOptions;
import com.jwebmp.plugins.quickforms.annotations.AnnotationDefaults;
import com.jwebmp.plugins.quickforms.annotations.CancelButtonField;
import com.jwebmp.plugins.quickforms.annotations.CheckboxField;
import com.jwebmp.plugins.quickforms.annotations.ColorField;
import com.jwebmp.plugins.quickforms.annotations.DatePickerField;
import com.jwebmp.plugins.quickforms.annotations.DateTimePickerField;
import com.jwebmp.plugins.quickforms.annotations.DecimalField;
import com.jwebmp.plugins.quickforms.annotations.EmailField;
import com.jwebmp.plugins.quickforms.annotations.ErrorMessages;
import com.jwebmp.plugins.quickforms.annotations.FileField;
import com.jwebmp.plugins.quickforms.annotations.HeaderField;
import com.jwebmp.plugins.quickforms.annotations.HiddenField;
import com.jwebmp.plugins.quickforms.annotations.LabelField;
import com.jwebmp.plugins.quickforms.annotations.NumberField;
import com.jwebmp.plugins.quickforms.annotations.PasswordField;
import com.jwebmp.plugins.quickforms.annotations.RadioField;
import com.jwebmp.plugins.quickforms.annotations.ResetButtonField;
import com.jwebmp.plugins.quickforms.annotations.SearchField;
import com.jwebmp.plugins.quickforms.annotations.SelectField;
import com.jwebmp.plugins.quickforms.annotations.SubHeaderField;
import com.jwebmp.plugins.quickforms.annotations.SubmitButtonField;
import com.jwebmp.plugins.quickforms.annotations.SwitchField;
import com.jwebmp.plugins.quickforms.annotations.TelephoneField;
import com.jwebmp.plugins.quickforms.annotations.TextAreaField;
import com.jwebmp.plugins.quickforms.annotations.TextField;
import com.jwebmp.plugins.quickforms.annotations.TimePickerField;
import com.jwebmp.plugins.quickforms.annotations.UrlField;
import com.jwebmp.plugins.quickforms.annotations.WebFormStartRow;
import com.jwebmp.plugins.quickforms.annotations.search.Mask;
import com.jwebmp.plugins.quickforms.annotations.search.SearchDisplay;
import com.jwebmp.plugins.quickforms.annotations.search.Searchable;
import com.jwebmp.plugins.quickforms.annotations.states.WebEditable;
import com.jwebmp.plugins.quickforms.annotations.states.WebReadOnly;
import com.jwebmp.plugins.quickforms.annotations.states.WebReadOnlyPlainText;
import com.jwebmp.plugins.quickforms.services.IAnnotationFieldHandler;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Renders one annotated field as Bootstrap 5 / Angular form components.
 */
final class FieldRenderer {
    /** Annotations that choose the control for a field; at most one may be present. */
    private static final List<Class<? extends Annotation>> CONTROL_ANNOTATIONS = List.of(TextField.class,
            TextAreaField.class, EmailField.class, PasswordField.class, TelephoneField.class, UrlField.class,
            NumberField.class, DecimalField.class, CheckboxField.class, SwitchField.class, SelectField.class,
            DatePickerField.class, DateTimePickerField.class, TimePickerField.class, ColorField.class,
            HiddenField.class, HeaderField.class, SubHeaderField.class, SubmitButtonField.class,
            CancelButtonField.class, ResetButtonField.class);

    /** Annotations from the vocabulary that Bootstrap 5 QuickForms does not render. */
    private static final List<Class<? extends Annotation>> UNSUPPORTED = List.of(RadioField.class,
            FileField.class, SearchField.class, Searchable.class, Mask.class, SearchDisplay.class,
            WebReadOnlyPlainText.class);

    private static final Set<Class<?>> INTEGER_TYPES = Set.of(byte.class, Byte.class, short.class, Short.class,
            int.class, Integer.class, long.class, Long.class, BigInteger.class);
    private static final Set<Class<?>> DECIMAL_TYPES = Set.of(float.class, Float.class, double.class, Double.class,
            BigDecimal.class);

    private final QuickForms<?> owner;
    private final BSForm<?> form;
    private final String formId;
    private final boolean inline;

    FieldRenderer(QuickForms<?> owner, BSForm<?> form, String formId, boolean inline) {
        this.owner = owner;
        this.form = form;
        this.formId = formId;
        this.inline = inline;
    }

    /**
     * Where the field is rendered.
     */
    private record Spec(Field field, String id, String name, String binding, String label) {}

    private record TextSpec(String placeholder, int minLength, int maxLength, boolean required, String regex,
                            String regexBind, String style, String classes) {}

    QuickForms.Rendered render(Field field, IAnnotationFieldHandler<?> handler, boolean renderDefaults) {
        if (handler != null) {
            return custom(field, handler);
        }
        for (Class<? extends Annotation> unsupported : UNSUPPORTED) {
            if (field.isAnnotationPresent(unsupported)) {
                throw new UnsupportedOperationException("@" + unsupported.getSimpleName() + " on "
                        + QuickForms.describe(field) + " is not supported by Bootstrap 5 QuickForms");
            }
        }
        List<Annotation> controls = new ArrayList<>();
        for (Class<? extends Annotation> type : CONTROL_ANNOTATIONS) {
            Annotation present = field.getAnnotation(type);
            if (present != null) {
                controls.add(present);
            }
        }
        if (controls.size() > 1) {
            throw new IllegalStateException(QuickForms.describe(field) + " carries conflicting control annotations "
                    + controls.stream().map(a -> "@" + a.annotationType().getSimpleName()).toList());
        }
        LabelField labelField = field.getAnnotation(LabelField.class);
        Spec spec = spec(field, labelField);

        if (controls.isEmpty()) {
            if (labelField != null) {
                BSFormLabel<?> label = new BSFormLabel<>(labelField.value());
                applyClassesAndStyle(label, labelField.classes(), labelField.style());
                return new QuickForms.Rendered(label, null, false, null);
            }
            if (!renderDefaults) {
                return null;
            }
            return renderDefault(spec);
        }

        Annotation control = controls.get(0);
        return switch (control) {
            case TextField a -> text(spec, new InputTextType<>(), "TextField", textSpec(a.placeholder(), a.minLength(),
                    a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            case TextAreaField a -> text(spec, new InputTextAreaType<>(), "TextAreaField", textSpec(a.placeholder(),
                    a.minLength(), a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            case EmailField a -> text(spec, new InputEmailType<>(), "EmailField", textSpec(a.placeholder(),
                    a.minLength(), a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            case PasswordField a -> {
                if (a.isConfirmPassword()) {
                    throw new UnsupportedOperationException("@PasswordField(isConfirmPassword = true) on "
                            + QuickForms.describe(field) + " is not supported; confirmation needs a cross-field validator");
                }
                yield text(spec, new InputPasswordType<>(), "PasswordField", textSpec(a.placeholder(), a.minLength(),
                        a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            }
            case TelephoneField a -> text(spec, new InputTelephoneType<>(), "TelephoneField", textSpec("",
                    a.minLength(), a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            case UrlField a -> text(spec, new InputUrlType<>(), "UrlField", textSpec(a.placeholder(), a.minLength(),
                    a.maxLength(), a.required(), a.regex(), a.regexBind(), a.style(), a.classes()));
            case NumberField a -> number(spec, "NumberField", a.placeholder(), a.required(),
                    a.minimumValue(), a.maximumValue(), AnnotationDefaults.isSet(a.minimumValue()),
                    AnnotationDefaults.isSet(a.maximumValue()), a.step(), a.regex(), a.regexBind(), a.style(),
                    a.classes());
            case DecimalField a -> number(spec, "DecimalField", a.placeholder(), a.required(), a.minimumValue(),
                    a.maximumValue(), AnnotationDefaults.isSet(a.minimumValue()),
                    AnnotationDefaults.isSet(a.maximumValue()), a.step(), a.regex(), a.regexBind(), a.style(),
                    a.classes());
            case CheckboxField a -> checkbox(spec, "CheckboxField", false, a.required(), a.style(), a.classes());
            case SwitchField a -> {
                if (!a.onText().isEmpty() || !a.offText().isEmpty()) {
                    throw new UnsupportedOperationException("@SwitchField onText/offText on "
                            + QuickForms.describe(field) + " are not supported; Bootstrap 5 switches have no on/off text");
                }
                rejectPattern(spec, "SwitchField", a.regex(), a.regexBind());
                yield checkbox(spec, "SwitchField", true, a.required(), a.style(), a.classes());
            }
            case SelectField a -> select(spec, a);
            case DatePickerField a -> temporal(spec, new InputDateType<>(), "DatePickerField",
                    Set.of(LocalDate.class, String.class), a.required(), a.regex(), a.regexBind(), a.style(),
                    a.classes());
            case DateTimePickerField a -> temporal(spec, dateTimeInput(), "DateTimePickerField",
                    Set.of(LocalDateTime.class, String.class), a.required(), a.regex(), a.regexBind(), a.style(),
                    a.classes());
            case TimePickerField a -> temporal(spec, new InputTimeType<>(), "TimePickerField",
                    Set.of(LocalTime.class, String.class), a.required(), a.regex(), a.regexBind(), a.style(),
                    a.classes());
            case ColorField a -> color(spec, a);
            case HiddenField a -> hidden(spec, a);
            case HeaderField a -> heading(spec, new H5<>(headingText(spec, a.label())), "mt-3", a.classes(), a.style());
            case SubHeaderField a -> heading(spec, new H6<>(headingText(spec, a.label())), "mt-2", a.classes(), a.style());
            case SubmitButtonField a -> {
                rejectPattern(spec, "SubmitButtonField", a.regex(), a.regexBind());
                yield submit(spec, a);
            }
            case CancelButtonField a -> {
                rejectPattern(spec, "CancelButtonField", a.regex(), a.regexBind());
                BSButton<?> button = new BSButton<>(spec.label());
                button.addClass(BSButtonOptions.Btn_Secondary);
                applyClassesAndStyle(button, a.classes(), a.style());
                yield new QuickForms.Rendered(button, null, true, null);
            }
            case ResetButtonField a -> {
                rejectPattern(spec, "ResetButtonField", a.regex(), a.regexBind());
                BSButton<?> button = form.createResetButton(BSButtonOptions.Btn_Secondary, null);
                button.setText(spec.label());
                applyClassesAndStyle(button, a.classes(), a.style());
                yield new QuickForms.Rendered(button, null, true, null);
            }
            default -> throw new IllegalStateException("Unhandled control annotation " + control);
        };
    }

    // -- custom handlers ----------------------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private QuickForms.Rendered custom(Field field, IAnnotationFieldHandler<?> handler) {
        Annotation annotation = field.getAnnotation(handler.annotationType());
        IComponentHierarchyBase<?, ?> component =
                ((IAnnotationFieldHandler<Annotation>) handler).buildField(owner, field, annotation);
        if (component == null) {
            throw new IllegalStateException("The handler for @" + handler.annotationType().getSimpleName()
                    + " returned no component for " + QuickForms.describe(field));
        }
        return new QuickForms.Rendered(component, null, false, null);
    }

    // -- defaults from the Java type ---------------------------------------------------------------------------------

    private QuickForms.Rendered renderDefault(Spec spec) {
        Class<?> type = spec.field().getType();
        if (CharSequence.class.isAssignableFrom(type) || type == char.class || type == Character.class) {
            return text(spec, new InputTextType<>(), "default",
                    textSpec("", AnnotationDefaults.UNSET_INT, AnnotationDefaults.UNSET_INT, false, "", "", "", ""));
        }
        if (INTEGER_TYPES.contains(type) || DECIMAL_TYPES.contains(type)) {
            return number(spec, "default", "", false, 0, 0, false, false, 0d, "", "", "", "");
        }
        if (type == boolean.class || type == Boolean.class) {
            return checkbox(spec, "default", false, false, "", "");
        }
        if (type == LocalDate.class) {
            return temporal(spec, new InputDateType<>(), "default", Set.of(LocalDate.class), false, "", "", "", "");
        }
        if (type == LocalDateTime.class) {
            return temporal(spec, dateTimeInput(), "default", Set.of(LocalDateTime.class), false, "", "",
                    "", "");
        }
        if (type == LocalTime.class) {
            return temporal(spec, new InputTimeType<>(), "default", Set.of(LocalTime.class), false, "", "", "", "");
        }
        if (enumType(spec.field()) != null) {
            return select(spec, null);
        }
        throw unsupportedType(spec.field(), "default rendering", "text, number, boolean, enum, java.time date types");
    }

    // -- controls ----------------------------------------------------------------------------------------------------

    private TextSpec textSpec(String placeholder, int min, int max, boolean required, String regex,
                              String regexBind, String style, String classes) {
        return new TextSpec(placeholder, min, max, required, regex, regexBind, style, classes);
    }

    private QuickForms.Rendered text(Spec spec, Input<?, ?> input, String annotation, TextSpec text) {
        Class<?> type = spec.field().getType();
        if (!(CharSequence.class.isAssignableFrom(type) || type == char.class || type == Character.class)) {
            throw unsupportedType(spec.field(), "@" + annotation, "String, CharSequence, char");
        }
        checkLength(spec.field(), text.minLength(), text.maxLength());
        checkPattern(spec.field(), text.regex());
        BSFormGroup<?, ? extends Input<?, ?>> group = group(spec, input);
        if (!text.placeholder().isEmpty()) {
            input.setPlaceholder(text.placeholder());
        }
        if (AnnotationDefaults.isSet(text.minLength())) {
            input.setMinimumLength(text.minLength());
        }
        if (AnnotationDefaults.isSet(text.maxLength())) {
            input.setMaximumLength(text.maxLength());
        }
        if (text.required()) {
            input.setRequired();
        }
        if (input instanceof InputEmailType<?>) {
            // type="email" alone only constrains the browser; Angular's template forms apply Validators.email through the
            // email attribute, without which a malformed address leaves the form valid and the submit button enabled
            input.addAttribute("email", "");
        }
        if (!text.regex().isEmpty()) {
            input.setPattern(text.regex(), true);
        }
        if (!text.regexBind().isEmpty()) {
            input.addAttribute("[pattern]", text.regexBind());
        }
        applyClassesAndStyle(input, text.classes(), text.style());
        messages(spec.field(), group, text.required(), AnnotationDefaults.isSet(text.minLength()),
                AnnotationDefaults.isSet(text.maxLength()), false, false,
                !text.regex().isEmpty() || !text.regexBind().isEmpty());
        readOnly(spec.field(), group, input, true);
        return new QuickForms.Rendered(group, spec.name(), false, null);
    }

    private QuickForms.Rendered number(Spec spec, String annotation, String placeholder, boolean required,
                                       Number min, Number max, boolean minSet, boolean maxSet, double step,
                                       String regex, String regexBind, String style, String classes) {
        Class<?> type = spec.field().getType();
        boolean decimal = DECIMAL_TYPES.contains(type);
        if (!decimal && !INTEGER_TYPES.contains(type)) {
            throw unsupportedType(spec.field(), "@" + annotation,
                    "byte, short, int, long, float, double and their wrappers, BigInteger, BigDecimal");
        }
        rejectPattern(spec, annotation, regex, regexBind);
        if (minSet && maxSet && min.doubleValue() > max.doubleValue()) {
            throw new IllegalArgumentException("@" + annotation + " on " + QuickForms.describe(spec.field())
                    + " has minimumValue " + min + " greater than maximumValue " + max);
        }
        if (step < 0 || Double.isNaN(step) || Double.isInfinite(step)) {
            throw new IllegalArgumentException("@" + annotation + " on " + QuickForms.describe(spec.field())
                    + " has an invalid step " + step);
        }
        InputNumberType<?> input = new InputNumberType<>();
        BSFormGroup<?, ? extends Input<?, ?>> group = group(spec, input);
        if (!placeholder.isEmpty()) {
            input.setPlaceholder(placeholder);
        }
        if (required) {
            input.setRequired();
        }
        if (minSet) {
            input.addAttribute("min", plain(min));
        }
        if (maxSet) {
            input.addAttribute("max", plain(max));
        }
        if (step > 0) {
            input.addAttribute("step", plain(step));
        } else if (decimal) {
            input.addAttribute("step", "any");
        }
        applyClassesAndStyle(input, classes, style);
        messages(spec.field(), group, required, false, false, minSet, maxSet, false);
        readOnly(spec.field(), group, input, true);
        return new QuickForms.Rendered(group, spec.name(), false, null);
    }

    private QuickForms.Rendered checkbox(Spec spec, String annotation, boolean asSwitch, boolean required,
                                         String style, String classes) {
        Class<?> type = spec.field().getType();
        if (type != boolean.class && type != Boolean.class) {
            throw unsupportedType(spec.field(), "@" + annotation, "boolean, Boolean");
        }
        InputCheckBoxType<?> input = new InputCheckBoxType<>();
        input.setID(spec.id());
        input.setName(spec.name());
        BSCheckBoxGroup<?> group = new BSCheckBoxGroup<>();
        group.setForm(form);
        group.addClass("mb-3");
        if (asSwitch) {
            group.addClass("form-switch");
            input.addAttribute("role", "switch");
        }
        group.addLabel(spec.label());
        group.setInput(input);
        input.removeAttribute("aria-describedby");
        input.bind(spec.binding());
        if (required) {
            input.setRequired();
        }
        applyClassesAndStyle(input, classes, style);
        messages(spec.field(), group, required, false, false, false, false, false);
        readOnly(spec.field(), group, input, false);
        inlineColumn(group);
        return new QuickForms.Rendered(group, spec.name(), false, null);
    }

    private QuickForms.Rendered select(Spec spec, SelectField annotation) {
        Class<?> enumType = enumType(spec.field());
        if (enumType == null) {
            throw unsupportedType(spec.field(), "@SelectField", "an enum, or a Collection/array of an enum"
                    + " (selects over object collections with @WebSelectComponent are not supported)");
        }
        boolean collection = isCollectionLike(spec.field().getType());
        boolean multiple = annotation != null && annotation.multiple();
        if (annotation != null && multiple != collection) {
            throw new IllegalArgumentException("@SelectField(multiple = " + multiple + ") on "
                    + QuickForms.describe(spec.field()) + " does not match its type "
                    + spec.field().getType().getSimpleName() + "; multiple selection requires a Collection or array"
                    + " field and a Collection or array field requires multiple = true");
        }
        InputSelectType<?> input = new InputSelectType<>();
        BSFormGroup<?, ? extends Input<?, ?>> group = group(spec, input);
        input.removeClass(BSFormGroupOptions.Form_Control);
        input.addClass("form-select");
        input.setMultiple(collection);
        List<String> options = new ArrayList<>();
        for (Object constant : enumType.getEnumConstants()) {
            String name = ((Enum<?>) constant).name();
            options.add(name);
            Option<?> option = new Option<>(humanize(name));
            option.setValue(name);
            input.add(option);
        }
        boolean required = annotation != null && annotation.required();
        if (required) {
            input.setRequired();
        }
        if (annotation != null) {
            applyClassesAndStyle(input, annotation.classes(), annotation.style());
            rejectPattern(spec, "SelectField", annotation.regex(), annotation.regexBind());
        }
        messages(spec.field(), group, required, false, false, false, false, false);
        readOnly(spec.field(), group, input, false);
        return new QuickForms.Rendered(group, spec.name(), false, Collections.unmodifiableList(options));
    }

    private QuickForms.Rendered temporal(Spec spec, Input<?, ?> input, String annotation, Set<Class<?>> types,
                                         boolean required, String regex, String regexBind, String style,
                                         String classes) {
        if (!types.contains(spec.field().getType())) {
            throw unsupportedType(spec.field(), "@" + annotation,
                    types.stream().map(Class::getSimpleName).sorted().toList().toString()
                            + " (use java.time types; java.util.Date is not supported)");
        }
        rejectPattern(spec, annotation, regex, regexBind);
        BSFormGroup<?, ? extends Input<?, ?>> group = group(spec, input);
        if (required) {
            input.setRequired();
        }
        applyClassesAndStyle(input, classes, style);
        messages(spec.field(), group, required, false, false, false, false, false);
        readOnly(spec.field(), group, input, true);
        return new QuickForms.Rendered(group, spec.name(), false, null);
    }

    private QuickForms.Rendered color(Spec spec, ColorField annotation) {
        Class<?> type = spec.field().getType();
        if (!CharSequence.class.isAssignableFrom(type)) {
            throw unsupportedType(spec.field(), "@ColorField", "String (a #rrggbb value)");
        }
        rejectPattern(spec, "ColorField", annotation.regex(), annotation.regexBind());
        InputColourType<?> input = new InputColourType<>();
        BSFormGroup<?, ? extends Input<?, ?>> group = group(spec, input);
        input.addClass("form-control-color");
        if (annotation.required()) {
            input.setRequired();
        }
        applyClassesAndStyle(input, annotation.classes(), annotation.style());
        messages(spec.field(), group, annotation.required(), false, false, false, false, false);
        readOnly(spec.field(), group, input, false);
        return new QuickForms.Rendered(group, spec.name(), false, null);
    }

    private QuickForms.Rendered hidden(Spec spec, HiddenField annotation) {
        rejectPattern(spec, "HiddenField", annotation.regex(), annotation.regexBind());
        InputHiddenType<?> input = new InputHiddenType<>();
        input.setID(spec.id());
        input.setName(spec.name());
        input.bind(spec.binding());
        applyClassesAndStyle(input, annotation.classes(), annotation.style());
        return new QuickForms.Rendered(input, spec.name(), false, null);
    }

    private QuickForms.Rendered heading(Spec spec, IComponentHierarchyBase<?, ?> heading, String margin,
                                        String classes, String style) {
        heading.addClass(margin);
        applyClassesAndStyle(heading, classes, style);
        return new QuickForms.Rendered(wrap(heading), null, false, null);
    }

    private String headingText(Spec spec, String label) {
        return label.isBlank() ? humanize(spec.field().getName()) : label;
    }

    /**
     * The core InputDateTimeType emits the obsolete {@code datetime} token; browsers only implement datetime-local.
     */
    private static InputDateTimeType<?> dateTimeInput() {
        InputDateTimeType<?> input = new InputDateTimeType<>();
        input.setInputType(InputTypes.Datetime_local);
        return input;
    }

    private static DivSimple<?> wrap(IComponentHierarchyBase<?, ?> content) {
        DivSimple<?> wrapper = new DivSimple<>();
        wrapper.add((com.jwebmp.core.base.html.interfaces.GlobalChildren) content);
        return wrapper;
    }

    private QuickForms.Rendered submit(Spec spec, SubmitButtonField annotation) {
        BSButton<?> button = form.createSubmitButton(BSButtonOptions.Btn_Primary, null);
        button.setText(spec.label());
        if (annotation.activeOnFormValidationOnly()) {
            button.addAttribute("[disabled]", formId + ".invalid");
        }
        applyClassesAndStyle(button, annotation.classes(), annotation.style());
        return new QuickForms.Rendered(button, null, true, null);
    }

    // -- shared building blocks --------------------------------------------------------------------------------------

    private Spec spec(Field field, LabelField labelField) {
        String name = field.getName();
        String label = labelField != null && !labelField.value().isBlank() ? labelField.value() : humanize(name);
        return new Spec(field, formId + "_" + name, name, owner.getModelName() + "." + name, label);
    }

    private <I extends Input<?, ?>> BSFormGroup<?, I> group(Spec spec, I input) {
        input.setID(spec.id());
        input.setName(spec.name());
        BSFormGroup<?, I> group = new BSFormGroup<>();
        group.setForm(form);
        group.removeClass(BSFormGroupOptions.Form_Group);
        group.addClass("mb-3");
        BSFormLabel<?> label = group.addLabel(spec.label());
        label.addClass("form-label");
        group.setInput(input);
        input.removeAttribute("aria-describedby");
        input.bind(spec.binding());
        inlineColumn(group);
        return group;
    }

    private void inlineColumn(IComponentHierarchyBase<?, ?> group) {
        if (inline) {
            group.addClass("col-12");
        }
    }

    private void messages(Field field, BSFormGroup<?, ?> group, boolean required, boolean minLength,
                          boolean maxLength, boolean min, boolean max, boolean pattern) {
        ErrorMessages messages = field.getAnnotation(ErrorMessages.class);
        if (messages == null) {
            return;
        }
        if (!(required || minLength || maxLength || min || max || pattern)) {
            return;
        }
        String name = field.getName();
        if (name.equals(formId) || name.equals(owner.getModelName())) {
            throw new IllegalStateException(QuickForms.describe(field) + " uses @ErrorMessages but is named like the form id or"
                    + " model; the messages refer to the control by a template reference variable named after the"
                    + " field, which would shadow it. Rename the field.");
        }
        group.getInput().addAttribute("#" + name, "ngModel");
        if (required) {
            group.addMessage(InputErrorValidations.required, messages.requiredMessage());
        }
        if (minLength) {
            group.addMessage(InputErrorValidations.minLength, messages.minLengthMessage());
        }
        if (maxLength) {
            group.addMessage(InputErrorValidations.maxLength, messages.maxLengthMessage());
        }
        if (min) {
            group.addMessage(InputErrorValidations.min, messages.minMessage());
        }
        if (max) {
            group.addMessage(InputErrorValidations.max, messages.maxMessage());
        }
        if (pattern) {
            group.addMessage(InputErrorValidations.pattern, messages.patternMessage());
        }
        group.getMessages().addClass("text-danger small");
        group.add(group.getMessages());
    }

    private void readOnly(Field field, BSFormGroup<?, ?> group, Input<?, ?> input, boolean supportsReadonlyAttribute) {
        WebReadOnly readOnly = field.getAnnotation(WebReadOnly.class);
        boolean editable = field.isAnnotationPresent(WebEditable.class);
        if (readOnly == null && (!owner.isReadOnlyOverride() || editable)) {
            return;
        }
        if (readOnly != null) {
            applyClassesAndStyle(group, readOnly.classes(), readOnly.style());
        }
        if (supportsReadonlyAttribute) {
            group.setReadOnly(true);
        } else {
            input.addAttribute("disabled", "");
        }
    }

    private static void applyClassesAndStyle(IComponentHierarchyBase<?, ?> component, String classes, String style) {
        if (classes != null && !classes.isBlank()) {
            component.addClass(classes);
        }
        if (style != null && !style.isBlank()) {
            component.asAttributeBase().addStyle(style);
        }
    }

    DivSimple<?> newRow(WebFormStartRow annotation) {
        DivSimple<?> row = new DivSimple<>();
        row.addClass("row g-3");
        applyClassesAndStyle(row, annotation.classes(), annotation.style());
        return row;
    }

    void markAsColumn(IComponentHierarchyBase<?, ?> component) {
        component.addClass("col");
    }

    Map<String, Object> modelDefault(Object object, Field field, QuickForms.Rendered rendered) {
        Object value = readValue(object, field);
        if (value == null) {
            return Map.of();
        }
        return Map.of(field.getName(), JsonLiterals.value(value));
    }

    // -- validation and reflection helpers --------------------------------------------------------------------------

    private static void checkLength(Field field, int min, int max) {
        if (AnnotationDefaults.isSet(min) && min < 0) {
            throw new IllegalArgumentException("minLength on " + QuickForms.describe(field) + " is negative: " + min);
        }
        if (AnnotationDefaults.isSet(max) && max < 0) {
            throw new IllegalArgumentException("maxLength on " + QuickForms.describe(field) + " is negative: " + max);
        }
        if (AnnotationDefaults.isSet(min) && AnnotationDefaults.isSet(max) && min > max) {
            throw new IllegalArgumentException("minLength " + min + " is greater than maxLength " + max + " on "
                    + QuickForms.describe(field));
        }
    }

    private static void checkPattern(Field field, String regex) {
        if (regex.isEmpty()) {
            return;
        }
        try {
            Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("regex on " + QuickForms.describe(field) + " is not a valid regular"
                    + " expression: " + e.getDescription(), e);
        }
    }

    private static void rejectPattern(Spec spec, String annotation, String regex, String regexBind) {
        if (!regex.isEmpty() || !regexBind.isEmpty()) {
            throw new UnsupportedOperationException("regex/regexBind of @" + annotation + " on "
                    + QuickForms.describe(spec.field()) + " is not supported; a pattern only applies to text, textarea,"
                    + " email, password, telephone and url controls");
        }
    }

    private static UnsupportedOperationException unsupportedType(Field field, String usage, String supported) {
        return new UnsupportedOperationException(usage + " on " + QuickForms.describe(field) + " does not support the"
                + " field type " + field.getGenericType().getTypeName() + "; supported: " + supported
                + ". Mark the field @WebIgnore to leave it out of the form.");
    }

    private static boolean isCollectionLike(Class<?> type) {
        return Collection.class.isAssignableFrom(type) || type.isArray();
    }

    /**
     * The enum type behind a field, directly or as the element of a Collection/array, or null.
     */
    private static Class<?> enumType(Field field) {
        Class<?> type = field.getType();
        if (type.isEnum()) {
            return type;
        }
        if (type.isArray() && type.getComponentType().isEnum()) {
            return type.getComponentType();
        }
        if (Collection.class.isAssignableFrom(type) && field.getGenericType() instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            if (arguments.length == 1 && arguments[0] instanceof Class<?> element && element.isEnum()) {
                return element;
            }
        }
        return null;
    }

    private static String plain(Number number) {
        if (number instanceof Double || number instanceof Float) {
            return BigDecimal.valueOf(number.doubleValue()).stripTrailingZeros().toPlainString();
        }
        return number.toString();
    }

    private static String plain(double number) {
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

    static String humanize(String name) {
        String source = name.chars().anyMatch(Character::isLowerCase) ? name : name.toLowerCase();
        String spaced = source.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|_+", " ").trim();
        StringBuilder out = new StringBuilder();
        for (String word : spaced.split("\\s+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /**
     * Reads the current value of a field through its public accessor ({@code getX}, {@code isX} or the record style
     * {@code x()}), falling back to the field itself when the module opens it. Returns null when unreadable.
     */
    private static Object readValue(Object object, Field field) {
        String name = field.getName();
        String capitalised = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String candidate : List.of("get" + capitalised, "is" + capitalised, name)) {
            try {
                Method method = object.getClass().getMethod(candidate);
                if (method.getParameterCount() == 0 && !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                        && method.trySetAccessible()) {
                    return method.invoke(object);
                }
            } catch (NoSuchMethodException ignored) {
                // try the next accessor style
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to read " + QuickForms.describe(field), e);
            }
        }
        try {
            if (field.trySetAccessible()) {
                return field.get(object);
            }
        } catch (IllegalAccessException ignored) {
            // not readable: the control is rendered without an initial value
        }
        return null;
    }

}
