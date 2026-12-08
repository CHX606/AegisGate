package com.aegisgate.trade.management.channel;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aegisgate.trade.management.model.ModelInput;
import com.aegisgate.trade.management.model.ModelService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ChannelModelImportTest {
  private static ValidatorFactory validation;
  private ModelService models;
  private ChannelModelImport importer;

  @BeforeAll
  static void validators() {
    validation = Validation.buildDefaultValidatorFactory();
  }

  @AfterAll
  static void closeValidators() {
    validation.close();
  }

  @BeforeEach
  void setup() {
    ChannelService channels = mock(ChannelService.class);
    when(channels.require(7))
        .thenReturn(new Channel(7, "saved", "http://example.test", null, 1, true, null, null));
    models = mock(ModelService.class);
    importer = new ChannelModelImport(channels, models, validation.getValidator());
  }

  @Test
  void existingAliasesAndDuplicateSelectionsNeverOverwriteConfiguration() {
    when(models.aliasExists("existing")).thenReturn(true);
    var result = importer.run(7, input(List.of("new@模型", "existing", "new@模型")));
    assertThat(result.imported()).containsExactly("new@模型");
    assertThat(result.skipped()).containsExactly("existing");
    assertThat(result.importedCount()).isEqualTo(1);
    assertThat(result.skippedCount()).isEqualTo(1);
    var captured = ArgumentCaptor.forClass(ModelInput.class);
    verify(models, times(1)).create(captured.capture());
    ModelInput model = captured.getValue();
    assertThat(model.alias()).isEqualTo(model.displayName()).isEqualTo("new@模型");
    assertThat(model.routes().getFirst().channelId()).isEqualTo(7);
    assertThat(model.routes().getFirst().upstreamModel()).isEqualTo(model.alias());
    assertThat(model.inputPrice()).isEqualByComparingTo("3");
    assertThat(model.outputPrice()).isEqualByComparingTo("7");
    assertThat(model.enabled()).isTrue();
  }

  @Test
  void concurrentDuplicateIsSkippedOnlyAfterConfirmingTheAliasExists() {
    when(models.aliasExists("race")).thenReturn(false, true);
    when(models.create(any())).thenThrow(new DuplicateKeyException("concurrent alias"));
    var result = importer.run(7, input(List.of("race")));
    assertThat(result.importedCount()).isZero();
    assertThat(result.skipped()).containsExactly("race");
  }

  @Test
  void allIdsAndPricesAreValidatedBeforeAnyWrite() {
    assertThatThrownBy(() -> importer.run(7, input(List.of("valid", "密".repeat(43)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                importer.run(
                    7,
                    new ModelImportInput(List.of("valid"), new BigDecimal("-1"), BigDecimal.ONE)))
        .isInstanceOf(ConstraintViolationException.class);
    verifyNoInteractions(models);
  }

  @Test
  void unexpectedFailureReportsAlreadyCommittedProgress() {
    when(models.create(any()))
        .thenAnswer(
            call -> {
              ModelInput body = call.getArgument(0);
              if (body.alias().equals("second"))
                throw new IllegalStateException("database unavailable");
              return null;
            });
    assertThatThrownBy(() -> importer.run(7, input(List.of("first", "second"))))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
              assertThat(error.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
              assertThat(error.getReason()).contains("已导入 1", "跳过 0", "可重试", "不会覆盖");
              assertThat(error.getCause()).isInstanceOf(IllegalStateException.class);
            });
  }

  private ModelImportInput input(List<String> ids) {
    return new ModelImportInput(ids, new BigDecimal("3"), new BigDecimal("7"));
  }
}
