package com.portfolio.erp.common.sequence;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * ADR-07: 원자적 UPSERT 채번. 호출자 트랜잭션에 참여 → 업무 롤백 시 번호도 롤백(결번 없음).
 * 감수: 같은 종류·같은 날 문서 생성은 커밋까지 이 행에서 직렬화된다.
 */
@Service
@RequiredArgsConstructor
public class DocumentSequenceService {
    private final EntityManager em;

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(DocType type, LocalDate date) {
        Number seq = (Number) em.createNativeQuery("""
                        INSERT INTO document_sequences (doc_type, seq_date, last_seq) VALUES (:type, :date, 1)
                        ON CONFLICT (doc_type, seq_date) DO UPDATE SET last_seq = document_sequences.last_seq + 1
                        RETURNING last_seq""")
                .setParameter("type", type.name())
                .setParameter("date", date)
                .getSingleResult();
        return "%s-%s-%04d".formatted(type, date.format(DateTimeFormatter.BASIC_ISO_DATE), seq.intValue());
    }
}
