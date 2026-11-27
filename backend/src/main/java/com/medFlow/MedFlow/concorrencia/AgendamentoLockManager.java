package com.medFlow.MedFlow.concorrencia;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gerenciador de Locks de Concorrência na Camada de Aplicação (Módulo 3 - POO II).
 *
 * Implementa granularidade a nível de vaga/horário de cada médico (medicoId:data:horario),
 * assegurando que duas threads concorrentes na mesma instância de JVM não executem
 * o bloco de validação e escrita simultaneamente.
 *
 * Também mantém um cache de curta duração (15s) para rejeição rápida pós-commit
 * sob rajadas de 100+ requisições simultâneas, evitando abrir dezenas de transações
 * redundantes no pool HikariCP quando a vaga já foi confirmada.
 */
@Component
public class AgendamentoLockManager {

    private static final long RESERVA_TTL_SEGUNDOS = 15L;

    private final ConcurrentHashMap<String, LockHolder> locks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, SlotReservado> slotsReservados = new ConcurrentHashMap<>();

    private static class LockHolder {
        final ReentrantLock lock = new ReentrantLock(true);
        int refCount = 0;
    }

    private record SlotReservado(String medicoNome, Instant expiraEm) {}

    public String gerarChave(Long medicoId, LocalDate data, String horario) {
        return "medico:" + medicoId + ":data:" + data + ":hora:" + horario;
    }

    public void adquirir(String chave) {
        LockHolder holder;
        synchronized (locks) {
            holder = locks.computeIfAbsent(chave, k -> new LockHolder());
            holder.refCount++;
        }
        holder.lock.lock();
    }

    public void liberar(String chave) {
        LockHolder holder;
        synchronized (locks) {
            holder = locks.get(chave);
            if (holder == null) return;
            holder.refCount--;
            if (holder.refCount <= 0) {
                locks.remove(chave);
            }
        }
        if (holder.lock.isHeldByCurrentThread()) {
            holder.lock.unlock();
        }
    }

    public void marcarOcupado(String chave, String medicoNome) {
        if (chave != null) {
            slotsReservados.put(chave, new SlotReservado(medicoNome, Instant.now().plusSeconds(RESERVA_TTL_SEGUNDOS)));
        }
    }

    public void marcarLivre(String chave) {
        if (chave != null) {
            slotsReservados.remove(chave);
        }
    }

    public Optional<String> obterReservaRecente(String chave) {
        if (chave == null) return Optional.empty();
        SlotReservado reserva = slotsReservados.get(chave);
        if (reserva == null) return Optional.empty();
        if (reserva.expiraEm().isBefore(Instant.now())) {
            slotsReservados.remove(chave, reserva);
            return Optional.empty();
        }
        return Optional.ofNullable(reserva.medicoNome());
    }
}
