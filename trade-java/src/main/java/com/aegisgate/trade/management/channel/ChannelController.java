package com.aegisgate.trade.management.channel;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/channels")
public class ChannelController {
  private final ChannelMapper channels;
  private final ChannelService service;
  private final ChannelProbe probe;

  public ChannelController(ChannelMapper channels, ChannelService service, ChannelProbe probe) {
    this.channels = channels;
    this.service = service;
    this.probe = probe;
  }

  @GetMapping
  public List<Channel> list() {
    return channels.all();
  }

  @PostMapping
  public Channel create(@Valid @RequestBody ChannelInput body) {
    return service.create(body);
  }

  @PutMapping("/{id}")
  public Channel update(@PathVariable long id, @Valid @RequestBody ChannelInput body) {
    return service.update(id, body);
  }

  @DeleteMapping("/{id}")
  public void delete(@PathVariable long id) {
    service.require(id);
    channels.delete(id);
  }

  @PostMapping("/{id}/probe")
  public ChannelProbe.Result probe(@PathVariable long id) {
    return probe.run(service.require(id));
  }
}
