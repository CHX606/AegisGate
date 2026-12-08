package com.aegisgate.trade.management.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ModelService {
  private final ModelMapper models;

  public ModelService(ModelMapper models) {
    this.models = models;
  }

  public List<ModelView> all() {
    var routes = new HashMap<Long, List<ModelRoute>>();
    for (ModelMapper.BoundRoute row : models.allRoutes()) {
      routes.computeIfAbsent(row.modelId(), ignored -> new ArrayList<>()).add(row.route());
    }
    return models.all().stream()
        .map(row -> ModelView.of(row, routes.getOrDefault(row.id(), List.of())))
        .toList();
  }

  public ModelView require(long id) {
    ModelRow row = models.find(id);
    if (row == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Model not found");
    return ModelView.of(row, models.routes(id));
  }

  @Transactional
  public ModelView create(ModelInput body) {
    ModelIdentifiers.requireValid(body.alias());
    validateRoutes(body.routes());
    models.insert(body);
    long id = models.lastId();
    saveRoutes(id, body.routes());
    return require(id);
  }

  @Transactional
  public ModelView update(long id, ModelInput body) {
    ModelIdentifiers.requireValid(body.alias());
    require(id);
    validateRoutes(body.routes());
    models.update(id, body);
    models.clearRoutes(id);
    saveRoutes(id, body.routes());
    return require(id);
  }

  private void saveRoutes(long id, List<ModelRoute> routes) {
    for (ModelRoute route : routes) models.addRoute(id, route);
  }

  public boolean aliasExists(String alias) {
    return models.countAlias(alias) > 0;
  }

  private void validateRoutes(List<ModelRoute> routes) {
    var ids = new HashSet<Long>();
    for (ModelRoute route : routes) {
      if (!ids.add(route.channelId()))
        throw new IllegalArgumentException("Duplicate route channel");
    }
  }
}
