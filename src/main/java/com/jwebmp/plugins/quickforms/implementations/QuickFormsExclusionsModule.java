package com.jwebmp.plugins.quickforms.implementations;

import com.guicedee.client.services.config.IGuiceScanModuleExclusions;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/**
 * Keeps the QuickForms and QuickForms Annotations modules out of the classpath scan; neither holds scannable
 * components, the annotations are read reflectively from the user's own classes.
 */
public class QuickFormsExclusionsModule implements IGuiceScanModuleExclusions<QuickFormsExclusionsModule> {
    @Override
    public @NotNull Set<String> excludeModules() {
        return Set.of("com.jwebmp.plugins.quickforms", "com.jwebmp.plugins.quickforms.annotations");
    }
}
