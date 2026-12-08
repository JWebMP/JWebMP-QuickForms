package com.jwebmp.plugins.quickforms;

import com.jwebmp.plugins.quickforms.annotations.*;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebForm;
import com.jwebmp.plugins.quickforms.annotations.states.WebIgnore;

import java.time.LocalDate;
import java.util.List;

/**
 * Annotated sample object used by the rendering tests.
 */
@WebForm(name = "customerNg", classes = "needs-validation")
public class CustomerForm {
    public enum Tier {
        BASIC, PREMIUM_PLUS
    }

    @HeaderField(label = "Customer")
    private String header;

    @TextField(placeholder = "Full name", minLength = 2, maxLength = 40, required = true)
    @ErrorMessages
    private String fullName = "Ann \"The\" Smith";

    @EmailField(required = true)
    private String email;

    @NumberField(minimumValue = 0, maximumValue = 120)
    private int age = 42;

    @DecimalField(minimumValue = 0d, step = 0.25d)
    private double creditLimit = 10.5d;

    @CheckboxField
    private boolean newsletter = true;

    @SwitchField
    private boolean active;

    @SelectField(required = true)
    private Tier tier = Tier.PREMIUM_PLUS;

    @SelectField(multiple = true)
    private List<Tier> alsoInterestedIn = List.of(Tier.BASIC);

    @DatePickerField
    private LocalDate birthDate = LocalDate.of(1980, 1, 2);

    @TextAreaField(maxLength = 500)
    private String notes;

    @HiddenField
    private String reference = "r-1";

    @WebIgnore
    @TextField
    private String internalOnly = "secret";

    @SubmitButtonField(eventClass = Object.class)
    private String save;

    @ResetButtonField(eventClass = Object.class)
    private String reset;

    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public int getAge() { return age; }
    public double getCreditLimit() { return creditLimit; }
    public boolean isNewsletter() { return newsletter; }
    public boolean isActive() { return active; }
    public Tier getTier() { return tier; }
    public List<Tier> getAlsoInterestedIn() { return alsoInterestedIn; }
    public LocalDate getBirthDate() { return birthDate; }
    public String getNotes() { return notes; }
    public String getReference() { return reference; }
}
