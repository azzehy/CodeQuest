package com.codequest.backend;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;

@AnalyzeClasses(packages = "com.codequest.backend", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundariesTest {

	/** Feature modules must not form dependency cycles. */
	@ArchTest
	static final ArchRule modulesAreFreeOfCycles = SlicesRuleDefinition.slices()
			.matching("com.codequest.backend.(*)..")
			.should().beFreeOfCycles();
}
