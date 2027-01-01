package com.linkedin.metadata.aspect.validation;

import static com.linkedin.metadata.Constants.LOGICAL_PARENT_ASPECT_NAME;
import static com.linkedin.metadata.Constants.SCHEMA_METADATA_ASPECT_NAME;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.eq;

import com.datahub.context.OperationFingerprint;
import com.linkedin.common.Edge;
import com.linkedin.common.urn.Urn;
import com.linkedin.common.urn.UrnUtils;
import com.linkedin.entity.Aspect;
import com.linkedin.logical.LogicalParent;
import com.linkedin.metadata.aspect.CachingAspectRetriever;
import com.linkedin.metadata.aspect.GraphRetriever;
import com.linkedin.metadata.aspect.RetrieverContext;
import com.linkedin.metadata.aspect.batch.BatchItem;
import com.linkedin.metadata.aspect.plugins.config.AspectPluginConfig;
import com.linkedin.metadata.aspect.plugins.validation.AspectValidationException;
import com.linkedin.metadata.entity.SearchRetriever;
import com.linkedin.metadata.models.registry.EntityRegistry;
import com.linkedin.metadata.utils.SchemaFieldUtils;
import com.linkedin.schema.SchemaField;
import com.linkedin.schema.SchemaFieldArray;
import com.linkedin.schema.SchemaMetadata;
import com.linkedin.test.metadata.aspect.batch.TestMCP;
import com.linkedin.test.metadata.aspect.batch.TestPatchMCP;
import io.datahubproject.test.metadata.context.TestOperationContexts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class LogicalParentFieldPathValidatorTest {

  private static final Urn PARENT_DATASET =
      UrnUtils.getUrn("urn:li:dataset:(urn:li:dataPlatform:logical,model,PROD)");
  private static final Urn CHILD_DATASET =
      UrnUtils.getUrn("urn:li:dataset:(urn:li:dataPlatform:snowflake,db.t,PROD)");

  private final EntityRegistry registry =
      TestOperationContexts.systemContextNoSearchAuthorization().getEntityRegistry();

  private LogicalParentFieldPathValidator validator;
  private CachingAspectRetriever mockAspectRetriever;
  private RetrieverContext retrieverContext;

  private final Map<Urn, Aspect> schemaAspects = new HashMap<>();

  @BeforeMethod
  public void setup() {
    validator =
        new LogicalParentFieldPathValidator()
            .setConfig(
                AspectPluginConfig.builder()
                    .className("test")
                    .enabled(true)
                    .supportedOperations(List.of("UPSERT"))
                    .supportedEntityAspectNames(List.of())
                    .build());
    mockAspectRetriever = Mockito.mock(CachingAspectRetriever.class);
    schemaAspects.clear();
    Mockito.doAnswer(
            invocation -> {
              Set<Urn> requested = invocation.getArgument(1);
              Map<Urn, Map<String, Aspect>> result = new HashMap<>();
              requested.stream()
                  .filter(schemaAspects::containsKey)
                  .forEach(
                      urn ->
                          result.put(
                              urn, Map.of(SCHEMA_METADATA_ASPECT_NAME, schemaAspects.get(urn))));
              return result;
            })
        .when(mockAspectRetriever)
        .getLatestAspectObjects(
            any(OperationFingerprint.class), anySet(), eq(Set.of(SCHEMA_METADATA_ASPECT_NAME)));
    retrieverContext =
        io.datahubproject.metadata.context.RetrieverContext.builder()
            .searchRetriever(Mockito.mock(SearchRetriever.class))
            .graphRetriever(Mockito.mock(GraphRetriever.class))
            .cachingAspectRetriever(mockAspectRetriever)
            .build();
  }

  private void stubSchema(Urn datasetUrn, String... fieldPaths) {
    SchemaFieldArray fields = new SchemaFieldArray();
    for (String path : fieldPaths) {
      fields.add(new SchemaField().setFieldPath(path));
    }
    SchemaMetadata schema = new SchemaMetadata().setFields(fields);
    schemaAspects.put(datasetUrn, new Aspect(schema.data()));
  }

  private BatchItem columnLink(String childField, String parentField) {
    Urn childFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(CHILD_DATASET, childField);
    Urn parentFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(PARENT_DATASET, parentField);
    LogicalParent aspect =
        new LogicalParent().setParent(new Edge().setDestinationUrn(parentFieldUrn));
    return TestMCP.ofOneUpsertItem(childFieldUrn, aspect, registry).stream().findFirst().get();
  }

  @Test
  public void testValidWhenBothFieldPathsExist() {
    stubSchema(CHILD_DATASET, "id");
    stubSchema(PARENT_DATASET, "id");

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY, List.of(columnLink("id", "id")), retrieverContext)
            .toList();

    Assert.assertTrue(exceptions.isEmpty());
  }

  @Test
  public void testRejectsWhenParentFieldMissing() {
    stubSchema(CHILD_DATASET, "id");
    stubSchema(PARENT_DATASET, "other");

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY, List.of(columnLink("id", "id")), retrieverContext)
            .toList();

    Assert.assertFalse(exceptions.isEmpty());
  }

  @Test
  public void testRejectsWhenChildFieldMissing() {
    stubSchema(CHILD_DATASET, "other");
    stubSchema(PARENT_DATASET, "id");

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY, List.of(columnLink("id", "id")), retrieverContext)
            .toList();

    Assert.assertFalse(exceptions.isEmpty());
  }

  @Test
  public void testIgnoresUnlink() {
    // An unlink writes a LogicalParent with no parent edge; it must not be validated (and must not
    // read any schema).
    LogicalParent unlink = new LogicalParent();
    Urn childFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(CHILD_DATASET, "id");
    BatchItem item =
        TestMCP.ofOneUpsertItem(childFieldUrn, unlink, registry).stream().findFirst().get();

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(OperationFingerprint.EMPTY, List.of(item), retrieverContext)
            .toList();

    Assert.assertTrue(exceptions.isEmpty());
    Mockito.verifyNoInteractions(mockAspectRetriever);
  }

  /** A parent edge set via patch is validated from the patch's own value at the request stage. */
  @Test
  public void testPatchParentEdgeValidated() {
    stubSchema(CHILD_DATASET, "id");
    stubSchema(PARENT_DATASET, "other");

    Urn childFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(CHILD_DATASET, "id");
    Urn parentFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(PARENT_DATASET, "id");
    String ops =
        "[{\"op\":\"add\",\"path\":\"/parent\",\"value\":{\"destinationUrn\":\""
            + parentFieldUrn
            + "\"}}]";

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY,
                List.of(TestPatchMCP.of(childFieldUrn, LOGICAL_PARENT_ASPECT_NAME, ops)),
                retrieverContext)
            .toList();

    // parent field "id" does not exist on the parent schema
    Assert.assertFalse(exceptions.isEmpty());
  }

  @Test
  public void testBatchReadsEachSchemaOnce() {
    stubSchema(CHILD_DATASET, "id", "name");
    stubSchema(PARENT_DATASET, "id", "name");

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY,
                List.of(columnLink("id", "id"), columnLink("name", "name")),
                retrieverContext)
            .toList();

    Assert.assertTrue(exceptions.isEmpty());
    Mockito.verify(mockAspectRetriever, Mockito.times(1))
        .getLatestAspectObjects(
            any(OperationFingerprint.class), anySet(), eq(Set.of(SCHEMA_METADATA_ASPECT_NAME)));
  }

  @Test
  public void testPatchRemoveIgnored() {
    String ops = "[{\"op\":\"remove\",\"path\":\"/parent\"}]";
    Urn childFieldUrn = SchemaFieldUtils.generateSchemaFieldUrn(CHILD_DATASET, "id");

    List<AspectValidationException> exceptions =
        validator
            .validateProposedAspects(
                OperationFingerprint.EMPTY,
                List.of(TestPatchMCP.of(childFieldUrn, LOGICAL_PARENT_ASPECT_NAME, ops)),
                retrieverContext)
            .toList();

    Assert.assertTrue(exceptions.isEmpty());
    Mockito.verifyNoInteractions(mockAspectRetriever);
  }

  private BatchItem proposedSchema(Urn dataset, String field) {
    SchemaFieldArray fields = new SchemaFieldArray();
    fields.add(new SchemaField().setFieldPath(field));
    return TestMCP.ofOneUpsertItem(dataset, new SchemaMetadata().setFields(fields), registry)
        .iterator().next();
  }

  private void validateBatch(boolean reversed, boolean stored, String parentField, int expected) {
    // Match the schemaField.logicalParent registration in SpringStandardPluginConfiguration.
    validator.setConfig(AspectPluginConfig.builder()
        .className(LogicalParentFieldPathValidator.class.getName())
        .enabled(true)
        .supportedOperations(List.of("CREATE", "CREATE_ENTITY", "UPSERT", "UPDATE", "PATCH"))
        .supportedEntityAspectNames(List.of(AspectPluginConfig.EntityAspectName.builder()
            .entityName("schemaField").aspectName(LOGICAL_PARENT_ASPECT_NAME).build())).build());
    if (stored) {
      stubSchema(CHILD_DATASET, "id");
      stubSchema(PARENT_DATASET, "id");
    }
    BatchItem parent = proposedSchema(PARENT_DATASET, "id");
    BatchItem child = proposedSchema(CHILD_DATASET, "id");
    BatchItem link = columnLink("id", parentField);
    List<BatchItem> batch = reversed ? List.of(link, child, parent) : List.of(parent, child, link);
    Assert.assertFalse(validator.shouldApply(parent.getChangeType(), parent.getUrn(), parent.getAspectName()));
    Assert.assertTrue(validator.shouldApply(link.getChangeType(), link.getUrn(), link.getAspectName()));
    List<AspectValidationException> errors =
        validator.validateProposed(OperationFingerprint.EMPTY, batch, retrieverContext, null).toList();
    String details = errors.stream().map(e -> e.getMessage()).toList().toString();
    Assert.assertEquals(errors.size(), expected, details);
    if (expected == 1) {
      Assert.assertTrue(details.contains("missing") && details.contains("parent"), details);
    }
  }

  @Test
  public void proposedSchemasThenLink() {
    validateBatch(false, false, "id", 0);
  }

  @Test
  public void linkThenProposedSchemas() {
    validateBatch(true, false, "id", 0);
  }

  @Test
  public void storedSchemasThenValidLink() {
    validateBatch(false, true, "id", 0);
  }

  @Test
  public void storedSchemasThenInvalidLink() {
    validateBatch(true, true, "missing", 1);
  }
}
