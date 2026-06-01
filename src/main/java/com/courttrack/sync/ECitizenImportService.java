package com.courttrack.sync;

import java.util.ArrayList;
import java.util.List;

public class ECitizenImportService {
    
    public static class ParticipantImport {
        private final String firstName;
        private final String lastName;
        private final String nationalId;
        private final String phone;
        private final String email;
        private final String roleType; // e.g. Plaintiff, Defendant, Accused, Complainant, Advocate for Plaintiff

        public ParticipantImport(String firstName, String lastName, String nationalId, String phone, String email, String roleType) {
            this.firstName = firstName;
            this.lastName = lastName;
            this.nationalId = nationalId;
            this.phone = phone;
            this.email = email;
            this.roleType = roleType;
        }

        public String getFirstName() { return firstName; }
        public String getLastName() { return lastName; }
        public String getNationalId() { return nationalId; }
        public String getPhone() { return phone; }
        public String getEmail() { return email; }
        public String getRoleType() { return roleType; }
    }

    public static class ECitizenCaseImport {
        private final String referenceNumber;
        private final String caseNumber;
        private final String caseTitle;
        private final String caseCategory;
        private final String caseType;
        private final String priority;
        private final String description;
        private final String prosecutionCounsel;
        private final String judgeName;
        private final String locationOfOffence;
        private final String evidenceSummary;
        private final String hearingDates;
        private final String courtAssistant;
        
        private final List<ParticipantImport> participants = new ArrayList<>();
        private final double assessedFee;
        private final String feeDescription;

        public ECitizenCaseImport(String referenceNumber, String caseNumber, String caseTitle, String caseCategory, 
                                  String caseType, String priority, String description, String prosecutionCounsel, 
                                  String judgeName, String locationOfOffence, String evidenceSummary, 
                                  String hearingDates, String courtAssistant, double assessedFee, String feeDescription) {
            this.referenceNumber = referenceNumber;
            this.caseNumber = caseNumber;
            this.caseTitle = caseTitle;
            this.caseCategory = caseCategory;
            this.caseType = caseType;
            this.priority = priority;
            this.description = description;
            this.prosecutionCounsel = prosecutionCounsel;
            this.judgeName = judgeName;
            this.locationOfOffence = locationOfOffence;
            this.evidenceSummary = evidenceSummary;
            this.hearingDates = hearingDates;
            this.courtAssistant = courtAssistant;
            this.assessedFee = assessedFee;
            this.feeDescription = feeDescription;
        }

        public void addParticipant(ParticipantImport p) {
            participants.add(p);
        }

        public String getReferenceNumber() { return referenceNumber; }
        public String getCaseNumber() { return caseNumber; }
        public String getCaseTitle() { return caseTitle; }
        public String getCaseCategory() { return caseCategory; }
        public String getCaseType() { return caseType; }
        public String getPriority() { return priority; }
        public String getDescription() { return description; }
        public String getProsecutionCounsel() { return prosecutionCounsel; }
        public String getJudgeName() { return judgeName; }
        public String getLocationOfOffence() { return locationOfOffence; }
        public String getEvidenceSummary() { return evidenceSummary; }
        public String getHearingDates() { return hearingDates; }
        public String getCourtAssistant() { return courtAssistant; }
        public List<ParticipantImport> getParticipants() { return participants; }
        public double getAssessedFee() { return assessedFee; }
        public String getFeeDescription() { return feeDescription; }
    }

    public static ECitizenCaseImport pullFromECitizen(String referenceId) {
        if (referenceId == null) return null;
        
        String cleanId = referenceId.trim().toUpperCase();
        
        if ("EC-2026-8902".equals(cleanId)) {
            ECitizenCaseImport c = new ECitizenCaseImport(
                "EC-2026-8902",
                "MCCC/E092/2026",
                "Mombasa Maize Millers Ltd vs. Alpha Logistics Ltd",
                "Civil",
                "Commercial Dispute",
                "MEDIUM",
                "Claim for breach of contract and outstanding freight charges for transport of grain from Mombasa port to Nairobi depot.",
                null,
                "Hon. J. Kiprotich",
                "Mombasa Grain Terminal",
                "Invoices, Delivery notes, and Transport contracts signed between Mombasa Maize Millers and Alpha Logistics.",
                "2026-06-03, 2026-06-10",
                "Alice Mwangi",
                1500.00,
                "Filing Fee (Assessment) - Commercial Suite"
            );
            // Plaintiff Company contact
            c.addParticipant(new ParticipantImport("Mombasa Maize", "Millers Ltd", "CPR/2012/87910", "+254722000111", "legal@maizemillers.co.ke", "Plaintiff"));
            // Defendant Company contact
            c.addParticipant(new ParticipantImport("Alpha", "Logistics Ltd", "CPR/2015/09124", "+254733222333", "claims@alphatransports.com", "Defendant"));
            // Advocate Kuria (LSK) for Plaintiff
            c.addParticipant(new ParticipantImport("Kamau", "Kuria", "LSK/2024/09124", "+254720999888", "kuria@kamauadvocates.co.ke", "Advocate for Plaintiff"));
            // Advocate Mwangi (LSK) for Defendant
            c.addParticipant(new ParticipantImport("Jane", "Mwangi", "LSK/2023/07812", "+254731888777", "jane@mwangipartners.co.ke", "Advocate for Defendant"));
            return c;
        } 
        
        if ("EC-2026-4412".equals(cleanId)) {
            ECitizenCaseImport c = new ECitizenCaseImport(
                "EC-2026-4412",
                "HCSP/E412/2026",
                "In the Matter of the Estate of James Waweru (Deceased)",
                "Succession",
                "Administration of Estate",
                "LOW",
                "Petition for Grant of Letters of Administration Intestate of the estate of the late James Waweru by his widows.",
                null,
                "Hon. Justice A. Ongeri",
                "Nyeri Law Courts Area",
                "Death certificate of James Waweru, inventory of assets, family agreement signatures, consent of children.",
                "2026-06-04",
                "Alice Mwangi",
                3000.00,
                "Succession Petition Assessment Fee"
            );
            c.addParticipant(new ParticipantImport("Grace", "Wanjiku", "12908311", "+254722334455", "grace.wanjiku@yahoo.com", "Petitioner"));
            c.addParticipant(new ParticipantImport("Peter", "Njoroge", "32098412", "+254733445566", "njoroge.p@outlook.com", "Beneficiary"));
            c.addParticipant(new ParticipantImport("Esther", "Ndirangu", "LSK/2021/04510", "+254721456123", "ndirangu@estheradvocates.com", "Advocate for Petitioner"));
            return c;
        }
        
        if ("UAD-2026-1052".equals(cleanId)) {
            // ODPP Uadilifu Sync Case
            ECitizenCaseImport c = new ECitizenCaseImport(
                "UAD-2026-1052",
                "CR/038/2026",
                "Republic vs. Bernard Kiprop",
                "Criminal",
                "Theft of Motor Vehicle",
                "HIGH",
                "Accused is charged with Stealing a Motor Vehicle registration number KDF 812L, property of Mary Atieno, contrary to Section 278 of the Penal Code.",
                "Moses Ombati (ODPP)",
                "Hon. Senior Principal Magistrate S. Cheruiyot",
                "Westlands, Nairobi",
                "Arrest logs from Westlands Police Station, vehicle tracking logs from Safaricom, witness statements from car yard security guards.",
                "2026-06-02, 2026-06-15",
                "Alice Mwangi",
                500.00,
                "Criminal Assessment Fee (Summons Processing)"
            );
            c.addParticipant(new ParticipantImport("Bernard", "Kiprop", "32901245", "+254711333444", "bernard.kiprop@gmail.com", "Accused"));
            c.addParticipant(new ParticipantImport("Mary", "Atieno", "28901245", "+254722444555", "atieno.mary@gmail.com", "Complainant"));
            c.addParticipant(new ParticipantImport("David", "Ochieng", "LSK/2020/03982", "+254732987654", "ochieng@davidlaw.co.ke", "Defense Advocate"));
            return c;
        }

        return null;
    }
}
