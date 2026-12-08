package com.aegisgate.trade.management.model;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/models")
public class ModelController {
  private final ModelService service;
  private final ModelMapper models;

  public ModelController(ModelService service, ModelMapper models) {
    this.service = service;
    this.models = models;
  }

  @GetMapping
  public List<ModelView> all() {
    return service.all();
  }

  @PostMapping
  public ModelView create(@Valid @RequestBody ModelInput body) {
    return service.create(body);
  }

  @PutMapping("/{id}")
  public ModelView update(@PathVariable long id, @Valid @RequestBody ModelInput body) {
    return service.update(id, body);
  }

  @DeleteMapping("/{id}")
  public void delete(@PathVariable long id) {
    service.require(id);
    models.delete(id);
  }
}
