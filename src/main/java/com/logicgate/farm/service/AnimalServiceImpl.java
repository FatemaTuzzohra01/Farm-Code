package com.logicgate.farm.service;

import com.logicgate.farm.domain.Animal;
import com.logicgate.farm.domain.Barn;
import com.logicgate.farm.domain.Color;
import com.logicgate.farm.repository.AnimalRepository;
import com.logicgate.farm.repository.BarnRepository;
import com.logicgate.farm.util.FarmUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@Transactional
public class AnimalServiceImpl implements AnimalService {

  private final AnimalRepository animalRepository;

  private final BarnRepository barnRepository;

  @Autowired
  public AnimalServiceImpl(AnimalRepository animalRepository, BarnRepository barnRepository) {
    this.animalRepository = animalRepository;
    this.barnRepository = barnRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public List<Animal> findAll() {
    return animalRepository.findAll();
  }

  @Override
  public void deleteAll() {
    animalRepository.deleteAll();
  }

  @Override
  public Animal addToFarm(Animal animal) {
    Color color = animal.getFavoriteColor();
    List<Barn> barns = new ArrayList<>(barnRepository.findByColor(color));
    List<Animal> animalsOfColor = animalRepository.findByFavoriteColor(color);
    int totalAnimals = animalsOfColor.size() + 1;
    int capacity = FarmUtils.barnCapacity();

    if (barns.isEmpty()) {
      Barn barn = barnRepository.save(new Barn(color.name(), color));
      animal.setBarn(barn);
      return animalRepository.save(animal);
    }

    int barnsNeeded = (int) Math.ceil((double) totalAnimals / capacity);

    if (barnsNeeded > barns.size()) {
      IntStream.range(barns.size(), barnsNeeded)
          .forEach(i -> barns.add(barnRepository.save(new Barn(color.name(), color))));

      animal.setBarn(barns.get(0));
      animal = animalRepository.save(animal);

      List<Animal> allAnimals = animalRepository.findByFavoriteColor(color);
      redistribute(allAnimals, barns);

      return animalRepository.getReferenceById(animal.getId());
    } else {
      Map<Long, Long> barnCounts = animalsOfColor.stream()
          .collect(Collectors.groupingBy(a -> a.getBarn().getId(), Collectors.counting()));

      Barn targetBarn = barns.stream()
          .min(Comparator.comparingLong(b -> barnCounts.getOrDefault(b.getId(), 0L)))
          .orElseThrow();

      animal.setBarn(targetBarn);
      return animalRepository.save(animal);
    }
  }

  @Override
  public void addToFarm(List<Animal> animals) {
    animals.forEach(this::addToFarm);
  }

  @Override
  public void removeFromFarm(Animal animal) {
    Color color = animal.getFavoriteColor();
    animalRepository.delete(animal);

    List<Animal> remainingAnimals = animalRepository.findByFavoriteColor(color);
    List<Barn> barns = new ArrayList<>(barnRepository.findByColor(color));

    if (remainingAnimals.isEmpty()) {
      barnRepository.deleteAll(barns);
      return;
    }

    int barnsNeeded = (int) Math.ceil((double) remainingAnimals.size() / FarmUtils.barnCapacity());

    if (barnsNeeded < barns.size()) {
      List<Barn> barnsToKeep = barns.stream().limit(barnsNeeded).collect(Collectors.toList());
      List<Barn> barnsToRemove = barns.stream().skip(barnsNeeded).collect(Collectors.toList());

      redistribute(remainingAnimals, barnsToKeep);
      barnRepository.deleteAll(barnsToRemove);
    } else {
      redistribute(remainingAnimals, barns);
    }
  }

  @Override
  public void removeFromFarm(List<Animal> animals) {
    animals.forEach(animal -> removeFromFarm(animalRepository.getReferenceById(animal.getId())));
  }

  private void redistribute(List<Animal> animals, List<Barn> barns) {
    IntStream.range(0, animals.size())
        .forEach(i -> animals.get(i).setBarn(barns.get(i % barns.size())));
    animalRepository.saveAll(animals);
  }
}
