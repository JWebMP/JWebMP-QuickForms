# JWebMP QuickForms

Generates a Bootstrap 5 / Angular template-driven form from an annotated object. Ported from the 2024 QuickForms
(DevelopmentSuite#155) to the current JWebMP stack: Java 25, Maven 4, Vert.x 5 era JWebMP, JPMS module
`com.jwebmp.plugins.quickforms`, parent `com.jwebmp:parent:2.0.3-SNAPSHOT`.

```java
@WebForm(name = "customerNg")
public class CustomerForm {
    @TextField(placeholder = "Full name", minLength = 2, maxLength = 40, required = true)
    @ErrorMessages
    private String fullName;

    @NumberField(minimumValue = 0, maximumValue = 120)
    private int age;

    @SelectField
    private Tier tier;                       // enum: options are the constants

    @SubmitButtonField(eventClass = Object.class)
    private String save;
    // getters (getX / isX / record accessors) provide the initial model values
}

var forms = new QuickForms<>(new CustomerForm()).setModelName("customer");
forms.build();                               // fail fast; rendering swallows child exceptions, see below
page.getBody().add(forms);                   // <form #customerNg="ngForm"> ... [(ngModel)]="customer.fullName"
String model = forms.renderModelDeclaration(); // customer = {"age":0};  (null values omitted), for the host component
```

## Target decision: Bootstrap 5 `BSForm` over AngularForms

The generated form is a `BSForm` from `JWebMP/Bootstrap` (Bootstrap 5), which itself extends `AngularForm` from
`JWebMP/AngularForms`. The two are one stack, not alternatives: AngularForms supplies the template-driven behaviour
(`#form="ngForm"`, `[(ngModel)]` + `name` on every control, validation message components), Bootstrap supplies the
form groups, labels and control classes. QuickForms builds `BSFormGroup`s with the real `Input*Type` controls and binds
them with `bind(...)`; it does not depend on any retired Bootstrap 3/4 wrapper (bootstrap-select, bootstrap-switch,
date-time pickers, bsquick-forms).

Differences from the original: the abstract `QuickForms<GROUP, J>` with a per-framework subclass, `IQuickForm`,
`QuickFormFieldGroup` and the row wrapper SPIs are replaced by a concrete `QuickForms<J extends QuickForms<J>>`
(every fluent setter returns `J`). `IAnnotationFieldHandler` remains as the extension point
(`QuickForms.addFieldHandler(...)` or `ServiceLoader`); handlers take precedence over built-in rendering.
Failures are no longer logged and skipped: they throw (see below).

## Supported (Bootstrap 5 mapping)

| Annotation / type | Rendered as |
|---|---|
| `@TextField`, `@TextAreaField`, `@EmailField`, `@PasswordField`, `@TelephoneField`, `@UrlField` on String/CharSequence/char | `form-control` text, textarea, email, password, tel, url with `placeholder`, `minlength`, `maxlength`, `required`, `pattern` (`regex`), `[pattern]` (`regexBind`) |
| `@NumberField`, `@DecimalField` on byte/short/int/long/float/double/wrappers/BigInteger/BigDecimal | `type=number` with `min`, `max`, `step` (`step="any"` for decimal types without a step) |
| `@CheckboxField`, `@SwitchField` on boolean | `form-check`, `form-check-input`; the switch adds `form-switch` and `role="switch"` |
| `@SelectField` on an enum, or a Collection/array of an enum | `form-select` with one option per constant; `multiple` must match the type |
| `@DatePickerField` (LocalDate), `@DateTimePickerField` (LocalDateTime), `@TimePickerField` (LocalTime), String | `type=date`, `datetime-local`, `time` |
| `@ColorField`, `@HiddenField` | `form-control-color`, hidden input |
| `@HeaderField`, `@SubHeaderField`, `@LabelField` | `h5`, `h6`, label text (also overrides the label of a control) |
| `@SubmitButtonField`, `@ResetButtonField`, `@CancelButtonField` | `btn btn-primary` / `btn-secondary`; submit is `[disabled]="<form>.invalid"` unless `activeOnFormValidationOnly=false`. Buttons are added after all fields. `eventClass` is not wired |
| `@ErrorMessages` | `#field="ngModel"` plus `*ngIf` messages for required/minlength/maxlength/min/max/pattern |
| `@WebForm` | form id (the `ngForm` reference), classes, style, `inline` (Bootstrap 5 `row row-cols-lg-auto`) |
| `@WebField`, `@WebReadOnly`, `@WebEditable`, `@WebIgnore`, `@WebFormStartRow`/`@WebFormEndRow` | group classes/style, readonly (checkbox, switch, select, colour are `disabled`), `setReadOnlyOverride`, skip, Bootstrap `row g-3` with `col` children (the field carrying `@WebFormEndRow` is the last one in the row) |
| `setRenderDefaults(true)` | un-annotated fields rendered from their Java type |

Controls use `name`=field name, `id`=`<formId>_<field>`, binding `<model>.<field>` (model defaults to the decapitalised
simple class name; set it with `setModelName`). The form id and, when `@ErrorMessages` is used, the field names become
Angular template reference variables, so they must not equal the model name; QuickForms throws if they do.

## Failures (never silent)

`IllegalArgumentException` for invalid constraints (negative or inverted lengths/ranges, negative or NaN step, invalid
regex, `multiple` not matching a Collection/array, bad `@WebForm` name, bad model name);
`UnsupportedOperationException` for an unsupported field type or annotation (message names the field);
`IllegalStateException` for a missing object, no renderable fields (add annotations or `setRenderDefaults(true)`),
conflicting control annotations, unbalanced rows, template-name collisions, or configuring after `build()`.
The core swallows exceptions of child components while a page renders, so call `build()` before adding the form to a
page to fail fast.

## Out of scope in this pass (throws `UnsupportedOperationException` where annotated)

`@RadioField`, `@FileField`, `@SearchField`, `@Searchable`, `@Mask`, `@SearchDisplay`, `@WebReadOnlyPlainText`,
`@WizardForm`, `@WebFormGroup`, `@WebSelectComponent` object-collection selects (only enums), confirm-password,
switch on/off texts, regex/regexBind on non-text controls, `java.util.Date`, button event wiring (`eventClass`),
`@LabelField.inline`, `showControlFeedback`, `precision`/`scale`, form submission/`formDataProvider` wiring, and
selects/validation beyond the annotation set. The wizard has no maintained Bootstrap 5 replacement.

## Gaps found in the maintained form APIs (not changed here)

`BSFormGroup` still adds the Bootstrap 4 `form-group` class and `BSForm.setInline` the removed `form-inline` (QuickForms
uses Bootstrap 5 classes instead), `BSFormGroup.addMessage` builds the messages component but never adds it to the group
(QuickForms adds it), core `InputDateTimeType` emits the obsolete `type="datetime"` (QuickForms switches to
`datetime-local`), and `BSFormGroup.setInput` writes an `aria-describedby` that points at an id the label never renders
(QuickForms removes it).

## JPMS and native image

Module `com.jwebmp.plugins.quickforms` `requires transitive` the annotations, Bootstrap and core modules, `uses
IAnnotationFieldHandler` and provides an `IGuiceScanModuleExclusions`. The annotated model classes are read
reflectively: field metadata needs only exported (or any) classes, the initial values need public accessors in an
exported package (or an opened package). A native image needs reflection registration for the model classes and the
`IAnnotationFieldHandler` service providers.

## Build

`mvn -o test` and `mvn -o verify` (Maven 4, JDK 25). Depends on `com.jwebmp.plugins:quick-forms-annotations`
(`mvn -o install` that module first). Tests render the annotated sample through `toString`, through a served page on the
shared testlib `BaseIntegrationTest` fixture, and cover the failure modes above.

## Browser verification

`src/test/browser/quickforms.spec.mjs` compiles the generated template with Angular's JIT compiler in Chrome (through the shared
`testlib/browser` harness) together with the model declaration the generated component carries, and checks: every annotated field
becomes the right Bootstrap control with the object's value, typing/toggling/selecting writes back to the model, the `required`, length,
number-range and e-mail constraints and their `@ErrorMessages` drive the validity and the submit guard, reset restores a pristine form,
the read-only override locks the controls, and the template fails loudly without `FormsModule`.

```powershell
mvn test -Dtest=QuickFormsBrowserFixtureTest        # writes target/browser-fixtures
node ../../testlib/browser/run.mjs .                 # runs src/test/browser/*.spec.mjs
```

The browser check found that `@EmailField` rendered `type="email"` without Angular's `email` validator attribute, so a malformed address left the
form valid and the submit button enabled; the attribute is now rendered.

Licence: Apache-2.0, see `LICENSE` and `NOTICE`.
