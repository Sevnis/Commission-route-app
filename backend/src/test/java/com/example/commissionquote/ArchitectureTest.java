package com.example.commissionquote;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.io.PrintStream;
import org.springframework.beans.factory.annotation.Autowired;

/** Package architecture rules from spec doc 02 §5. */
@AnalyzeClasses(
    packages = "com.example.commissionquote",
    importOptions = com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule domainIsFrameworkFree =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..api..",
              "..application..",
              "..vendor..",
              "..recording..",
              "..config..",
              "org.springframework..",
              "jakarta..");

  @ArchTest
  static final ArchRule apiDoesNotUseVendorOrRecording =
      noClasses()
          .that()
          .resideInAPackage("..api..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..vendor..", "..recording..");

  @ArchTest
  static final ArchRule vendorTypesStayInVendor =
      noClasses()
          .that()
          .resideOutsideOfPackage("..vendor..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..vendor..");

  @ArchTest
  static final ArchRule packagesAreFreeOfCycles =
      slices().matching("..commissionquote.(*)..").should().beFreeOfCycles();

  @ArchTest
  static final ArchRule noFieldInjection =
      fields()
          .that()
          .areAnnotatedWith(Autowired.class)
          .should()
          .notHaveRawType(
              new DescribedPredicate<JavaClass>("are any type") {
                @Override
                public boolean test(JavaClass input) {
                  return true;
                }
              })
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule noSystemOut =
      noClasses()
          .should()
          .dependOnClassesThat(
              new DescribedPredicate<JavaClass>("are PrintStream (System.out)") {
                @Override
                public boolean test(JavaClass input) {
                  return input.isAssignableTo(PrintStream.class);
                }
              });

  @ArchTest
  static final ArchRule noDoubleOrFloatFields =
      noFields()
          .that()
          .areDeclaredInClassesThat()
          .resideInAnyPackage("..domain..", "..api..", "..vendor..")
          .should()
          .haveRawType(
              new DescribedPredicate<JavaClass>("are double or float") {
                @Override
                public boolean test(JavaClass input) {
                  String name = input.getName();
                  return name.equals("double")
                      || name.equals("float")
                      || name.equals(Double.class.getName())
                      || name.equals(Float.class.getName());
                }
              });

  @ArchTest
  static final ArchRule applicationUsesOnlyServiceAnnotationFromSpring =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .dependOnClassesThat(
              new DescribedPredicate<JavaClass>("are Spring types other than @Service") {
                @Override
                public boolean test(JavaClass input) {
                  return input.getPackageName().startsWith("org.springframework")
                      && !input.getName().equals("org.springframework.stereotype.Service");
                }
              });
}
