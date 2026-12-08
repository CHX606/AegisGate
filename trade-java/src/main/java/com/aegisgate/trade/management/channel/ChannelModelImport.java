package com.aegisgate.trade.management.channel;

import com.aegisgate.trade.management.model.ModelIdentifiers;
import com.aegisgate.trade.management.model.ModelInput;
import com.aegisgate.trade.management.model.ModelRoute;
import com.aegisgate.trade.management.model.ModelService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChannelModelImport {
  private static final Logger LOG = LoggerFactory.getLogger(ChannelModelImport.class);
  private final ChannelService channels;
  private final ModelService models;
  private final Validator validator;

  public ChannelModelImport(ChannelService channels, ModelService models, Validator validator) {
    this.channels = channels;
    this.models = models;
    this.validator = validator;
  }

  public Result run(long channelId, ModelImportInput body) {
    channels.require(channelId);
    List<ModelInput> inputs = validate(channelId, body);
    var imported = new ArrayList<String>();
    var skipped = new ArrayList<String>();
    try {
      for (ModelInput input : inputs) {
        if (create(input)) imported.add(input.alias());
        else skipped.add(input.alias());
      }
    } catch (RuntimeException exception) {
      LOG.error(
          "Channel {} model import stopped after {} imports and {} skips",
          channelId,
          imported.size(),
          skipped.size(),
          exception);
      throw new ResponseStatusException(
          HttpStatus.INTERNAL_SERVER_ERROR,
          "导入中断，已导入 " + imported.size() + "、跳过 " + skipped.size() + "，可重试；已有模型不会覆盖",
          exception);
    }
    return new Result(imported.size(), skipped.size(), List.copyOf(imported), List.copyOf(skipped));
  }

  private List<ModelInput> validate(long channelId, ModelImportInput body) {
    var requestErrors = validator.validate(body);
    if (!requestErrors.isEmpty()) throw new ConstraintViolationException(requestErrors);
    var result = new ArrayList<ModelInput>();
    for (String value : new LinkedHashSet<>(body.modelIds())) {
      String id = ModelIdentifiers.requireValid(value);
      ModelInput input =
          new ModelInput(
              id,
              id,
              body.inputPrice(),
              body.outputPrice(),
              true,
              List.of(new ModelRoute(channelId, id)));
      var errors = validator.validate(input);
      if (!errors.isEmpty()) throw new ConstraintViolationException(errors);
      result.add(input);
    }
    return result;
  }

  private boolean create(ModelInput input) {
    if (models.aliasExists(input.alias())) return false;
    try {
      models.create(input);
      return true;
    } catch (DuplicateKeyException exception) {
      if (models.aliasExists(input.alias())) return false;
      throw exception;
    }
  }

  public record Result(
      int importedCount, int skippedCount, List<String> imported, List<String> skipped) {}
}
