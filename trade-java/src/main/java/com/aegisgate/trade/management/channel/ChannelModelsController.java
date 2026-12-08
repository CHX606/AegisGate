package com.aegisgate.trade.management.channel;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/channels/{id}/models")
public class ChannelModelsController {
  private final ChannelService channels;
  private final ChannelModelDiscovery discovery;
  private final ChannelModelImport importer;

  public ChannelModelsController(
      ChannelService channels, ChannelModelDiscovery discovery, ChannelModelImport importer) {
    this.channels = channels;
    this.discovery = discovery;
    this.importer = importer;
  }

  @GetMapping
  public ChannelModelDiscovery.Discovery discover(@PathVariable long id) {
    return discovery.discover(channels.require(id));
  }

  @PostMapping("/import")
  public ChannelModelImport.Result importModels(
      @PathVariable long id, @Valid @RequestBody ModelImportInput body) {
    return importer.run(id, body);
  }
}
