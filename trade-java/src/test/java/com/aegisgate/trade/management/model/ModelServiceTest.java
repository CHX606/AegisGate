package com.aegisgate.trade.management.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModelServiceTest {
  @Test
  void allBatchesRoutesWithoutPerModelQueries() {
    ModelMapper mapper = mock(ModelMapper.class);
    when(mapper.all())
        .thenReturn(
            List.of(
                new ModelRow(1L, "gpt-4o", "GPT-4o", BigDecimal.ONE, BigDecimal.TWO, true),
                new ModelRow(2L, "empty-model", "Empty", BigDecimal.ZERO, BigDecimal.ZERO, false)));
    when(mapper.allRoutes())
        .thenReturn(
            List.of(
                new ModelMapper.BoundRoute(1L, 10L, "openai-gpt-4o"),
                new ModelMapper.BoundRoute(1L, 20L, "azure-gpt-4o")));

    ModelService service = new ModelService(mapper);
    List<ModelView> views = service.all();

    assertThat(views).hasSize(2);
    assertThat(views.get(0).routes())
        .containsExactly(new ModelRoute(10L, "openai-gpt-4o"), new ModelRoute(20L, "azure-gpt-4o"));
    assertThat(views.get(1).routes()).isEmpty();
    verify(mapper, never()).routes(anyLong());
  }
}
