package com.usc.boardgames.gousc.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Entity
// Índices: partidas de cada jugador (perfil, emparejamiento) y lobby filtrado por estado y ordenado por fecha
@Table(name = "games", indexes = {
        @Index(name = "idx_games_black_player", columnList = "black_player_id"),
        @Index(name = "idx_games_white_player", columnList = "white_player_id"),
        @Index(name = "idx_games_status_created", columnList = "status, created_at")
})
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class Game {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private BoardSize boardSize;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private GameMode mode;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private GameStatus status;

    @Column(columnDefinition = "boolean default false")
    private Boolean matchmaking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "black_player_id", nullable = false)
    private User blackPlayer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "white_player_id")
    private User whitePlayer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winner_id")
    private User winner;

    /** Sala de revancha: solo este jugador puede unirse. En las salas normales es null. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserved_for_id")
    private User reservedFor;

    /** En una revancha, la partida de la que viene. */
    @Column
    private Long rematchOf;

    /** En una partida terminada, la revancha que se ha ofrecido (si la hay). */
    @Column
    private Long rematchId;

    @Column(nullable = false, columnDefinition = "text")
    private String boardState;

    @Column(nullable = false, columnDefinition = "text")
    private String previousBoardState;

    @Column(nullable = false, columnDefinition = "text")
    private String moveHistory;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private StoneColor currentTurn;

    @Column(nullable = false)
    private Integer consecutivePasses;

    @Column(nullable = false)
    private Integer capturesBlack;

    @Column(nullable = false)
    private Integer capturesWhite;

    @Column(nullable = false)
    private Double komi;

    @Column
    private Double finalScoreBlack;

    @Column
    private Double finalScoreWhite;

    @Column
    private Integer eloChangeBlack;

    @Column
    private Integer eloChangeWhite;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime finishedAt;

    /**
     * Partida nueva con sus valores iniciales. El constructor vacío deja todo a
     * null para poder usar la entidad como sonda de Query By Example.
     */
    public Game(BoardSize boardSize, GameMode mode, User blackPlayer) {
        this.boardSize = boardSize;
        this.mode = mode;
        this.blackPlayer = blackPlayer;
        this.status = GameStatus.WAITING;
        this.boardState = "{}";
        this.previousBoardState = "{}";
        this.moveHistory = "";
        this.currentTurn = StoneColor.BLACK;
        this.consecutivePasses = 0;
        this.capturesBlack = 0;
        this.capturesWhite = 0;
        this.komi = 6.5;
        this.createdAt = LocalDateTime.now();
    }
}
