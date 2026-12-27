package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageFeedbackTracker;
import io.github.omegau371.trueimpact.damage.DeferredDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlanner;
import io.github.omegau371.trueimpact.damage.VictimInfo;
import io.github.omegau371.trueimpact.diagnostic.T4ApplyForceExperiment;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.observation.DiagnosticStateManager;
import io.github.omegau371.trueimpact.physics.ContactType;
import io.github.omegau371.trueimpact.physics.ImpactMetrics;
import io.github.omegau371.trueimpact.sable.SableImpactCapture;
import io.github.omegau371.trueimpact.sable.SableT4Command;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class DiagnosticCommand {
   private DiagnosticCommand() {
   }

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher, boolean sableLoaded) {
      LiteralArgumentBuilder<CommandSourceStack> debug = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                           "debug"
                        )
                        .requires(src -> src.hasPermission(2)))
                     .then(
                        ((LiteralArgumentBuilder)Commands.literal("contacts").then(Commands.literal("on").executes(ctx -> setContacts(ctx, true))))
                           .then(Commands.literal("off").executes(ctx -> setContacts(ctx, false)))
                     ))
                  .then(
                     ((LiteralArgumentBuilder)Commands.literal("callbacks").then(Commands.literal("on").executes(ctx -> setCallbacks(ctx, true))))
                        .then(Commands.literal("off").executes(ctx -> setCallbacks(ctx, false)))
                  ))
               .then(
                  ((LiteralArgumentBuilder)Commands.literal("bodies").then(Commands.literal("on").executes(ctx -> setBodies(ctx, true))))
                     .then(Commands.literal("off").executes(ctx -> setBodies(ctx, false)))
               ))
            .then(Commands.literal("status").executes(DiagnosticCommand::status)))
         .then(Commands.literal("all").then(Commands.literal("off").executes(DiagnosticCommand::allOff)));
      LiteralArgumentBuilder<CommandSourceStack> experiment = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("experiment")
         .requires(src -> src.hasPermission(4));
      if (sableLoaded) {
         experiment = (LiteralArgumentBuilder<CommandSourceStack>)experiment.then(
            ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("t4")
                        .then(Commands.literal("bodies").executes(DiagnosticCommand::t4Bodies)))
                     .then(
                        Commands.literal("inspect").then(Commands.argument("runtimeId", IntegerArgumentType.integer(0)).executes(DiagnosticCommand::t4Inspect))
                     ))
                  .then(
                     Commands.literal("apply")
                        .then(
                           Commands.argument("runtimeId", IntegerArgumentType.integer(0))
                              .then(
                                 Commands.argument("fx", DoubleArgumentType.doubleArg())
                                    .then(
                                       Commands.argument("fy", DoubleArgumentType.doubleArg())
                                          .then(Commands.argument("fz", DoubleArgumentType.doubleArg()).executes(DiagnosticCommand::t4Apply))
                                    )
                              )
                        )
                  ))
               .then(
                  Commands.literal("apply-linear")
                     .then(
                        Commands.argument("runtimeId", IntegerArgumentType.integer(0))
                           .then(
                              Commands.argument("fx", DoubleArgumentType.doubleArg())
                                 .then(
                                    Commands.argument("fy", DoubleArgumentType.doubleArg())
                                       .then(Commands.argument("fz", DoubleArgumentType.doubleArg()).executes(DiagnosticCommand::t4ApplyLinear))
                                 )
                           )
                     )
               )
         );
      }

      dispatcher.register((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("trueimpact").then(debug)).then(experiment));
   }

   private static int setContacts(CommandContext<CommandSourceStack> ctx, boolean on) {
      DiagnosticConfig.ENABLED = on || DiagnosticConfig.ENABLED;
      DiagnosticConfig.LOG_RAW_CONTACTS = on;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI diag] contacts (T-3/T-5/T-6): " + (on ? "ON" : "OFF")), false);
      return 1;
   }

   private static int setCallbacks(CommandContext<CommandSourceStack> ctx, boolean on) {
      DiagnosticConfig.ENABLED = on || DiagnosticConfig.ENABLED;
      DiagnosticConfig.LOG_T1_CALLBACK_THREAD = on;
      DiagnosticConfig.LOG_T2_CALLBACK_COORD = on;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI diag] callbacks (T-1/T-2): " + (on ? "ON" : "OFF")), false);
      return 1;
   }

   private static int setBodies(CommandContext<CommandSourceStack> ctx, boolean on) {
      DiagnosticConfig.ENABLED = on || DiagnosticConfig.ENABLED;
      DiagnosticConfig.LOG_BODY_SNAPSHOTS = on;
      DiagnosticConfig.LOG_T7_VELOCITY_RATIO = on;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI diag] bodies + T-7: " + (on ? "ON" : "OFF")), false);
      return 1;
   }

   private static int status(CommandContext<CommandSourceStack> ctx) {
      int t4Pending = T4ApplyForceExperiment.pendingByKey.size();
      SableImpactCapture.RuntimeStats stats = SableImpactCapture.stats();
      ChatFormatting diagColor = DiagnosticConfig.ENABLED ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY;
      String diagText = "[TI diag] enabled="
         + DiagnosticConfig.ENABLED
         + " bodies="
         + DiagnosticConfig.LOG_BODY_SNAPSHOTS
         + " contacts="
         + DiagnosticConfig.LOG_RAW_CONTACTS
         + " callbacks_t1t2="
         + DiagnosticConfig.LOG_T1_CALLBACK_THREAD
         + " t7="
         + DiagnosticConfig.LOG_T7_VELOCITY_RATIO
         + " t4Pending="
         + t4Pending;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(diagText).withStyle(diagColor), false);
      ChatFormatting captureColor = DiagnosticConfig.ENABLED ? ChatFormatting.AQUA : ChatFormatting.GREEN;
      String diagNote = DiagnosticConfig.ENABLED ? "" : " [diagnostics=off]";
      String captureLine = "[TI capture]"
         + diagNote
         + " calls="
         + stats.totalProcessCalls()
         + " rawContacts="
         + stats.totalRawContactsSeen()
         + " records="
         + stats.totalImpactRecordsCreated()
         + " lastTick="
         + stats.lastTick()
         + " lastRecords="
         + stats.lastRecordCount()
         + " lastActiveImpact="
         + stats.lastActiveImpactCount()
         + " lastSustained="
         + stats.lastSustainedCount();
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(captureLine).withStyle(captureColor), false);
      String lastHitLine = "[TI capture last-hit] tick="
         + stats.lastNonZeroRecordTick()
         + " records="
         + stats.lastNonZeroRecordCount()
         + " activeImpact="
         + stats.lastNonZeroActiveImpactCount()
         + " sustained="
         + stats.lastNonZeroSustainedCount();
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(lastHitLine).withStyle(captureColor), false);
      ImpactMetrics rec = stats.lastRecordMetrics();
      if (rec == null) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(() -> Component.literal("[TI capture last-record-metrics] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         ChatFormatting recColor = rec.contactType() == ContactType.ACTIVE_IMPACT ? ChatFormatting.GOLD : ChatFormatting.YELLOW;
         String recText = "[TI capture last-record-metrics] tick="
            + rec.serverTick()
            + " type="
            + rec.contactType()
            + " energyJ="
            + fmt(rec.impactEnergyJ())
            + " normalJ="
            + fmt(rec.normalImpulseJ())
            + " pressureProxy="
            + fmt(rec.contactPressureProxy())
            + " stress="
            + fmt(rec.candidateStressEstimate())
            + " thresholdJ="
            + fmt(rec.materialThresholdJ())
            + " exceeds="
            + rec.exceedsThreshold();
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(recText).withStyle(recColor), false);
      }

      ImpactMetrics impact = stats.lastActiveImpactMetrics();
      if (impact == null) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(() -> Component.literal("[TI capture last-impact-metrics] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         String impText = "[TI capture last-impact-metrics] tick="
            + impact.serverTick()
            + " type="
            + impact.contactType()
            + " energyJ="
            + fmt(impact.impactEnergyJ())
            + " normalJ="
            + fmt(impact.normalImpulseJ())
            + "(T6-UC) pressureProxy="
            + fmt(impact.contactPressureProxy())
            + "(areaUC) stress="
            + fmt(impact.candidateStressEstimate())
            + " thresholdJ="
            + fmt(impact.materialThresholdJ())
            + " exceeds="
            + impact.exceedsThreshold();
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(impText).withStyle(ChatFormatting.GOLD), false);
      }

      SableImpactCapture.T8Stats t8 = stats.t8Stats();
      if (!t8.hasSamples()) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.literal(
                        "[TI capture T8-stats] n=0 [no valid T-8 samples yet; need ACTIVE_IMPACT with finite kineticDelta -- enable 'debug contacts on']"
                     )
                     .withStyle(ChatFormatting.DARK_GRAY),
               false
            );
      } else {
         String t8StatText = "[TI capture T8-stats] n="
            + t8.sampleCount()
            + " last="
            + fmt(t8.lastRatio())
            + " min="
            + fmt(t8.minRatio())
            + " avg="
            + fmt(t8.averageRatio())
            + " p50="
            + fmt(t8.p50Ratio())
            + " max="
            + fmt(t8.maxRatio());
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(t8StatText).withStyle(ChatFormatting.LIGHT_PURPLE), false);
      }

      if (impact == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI capture T8-impact] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         String velAvail = "startA:"
            + b(impact.hasStartVelA())
            + " startB:"
            + b(impact.hasStartVelB())
            + " postA:"
            + b(impact.hasPostVelA())
            + " postB:"
            + b(impact.hasPostVelB());
         boolean kineticAvail = !Double.isNaN(impact.kineticDeltaMagnitudeJ());
         String kineticLine = kineticAvail
            ? " kBefore="
               + fmt(impact.kineticBeforeJ())
               + " kAfter="
               + fmt(impact.kineticAfterJ())
               + " kDelta="
               + fmt(impact.kineticDeltaMagnitudeJ())
               + " ratio=kDelta/E="
               + fmtRatio(impact.kineticDeltaMagnitudeJ(), impact.impactEnergyJ())
            : " kDelta=NaN [start or post vels missing]";
         if (!impact.hasStartVelA() || !impact.hasStartVelB()) {
            kineticLine = kineticLine + " [enable 'debug contacts on' for start vels]";
         }

         String t8Full = "[TI capture T8-impact] tick="
            + impact.serverTick()
            + " J="
            + fmt(impact.totalImpulseJ())
            + " mEff="
            + fmt(impact.effectiveMassKpg())
            + " mA="
            + fmt(impact.massAKpg())
            + " mB="
            + fmt(impact.massBKpg())
            + " E=J^2/(2mEff)="
            + fmt(impact.impactEnergyJ())
            + " velAvail=["
            + velAvail
            + "]"
            + kineticLine;
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(t8Full).withStyle(ChatFormatting.LIGHT_PURPLE), false);
      }

      if (impact == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI capture T8-audit] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         double rawSum = impact.rawSumForce();
         double subDt = impact.substepDtUsed();
         double mEff8 = impact.effectiveMassKpg();
         double kDelta8 = impact.kineticDeltaMagnitudeJ();
         double eCurrent = impact.impactEnergyJ();
         double eNoDt = Double.isFinite(rawSum) && Double.isFinite(mEff8) && mEff8 > 0.0 ? rawSum * rawSum / (2.0 * mEff8) : Double.NaN;
         String auditLine = "[TI capture T8-audit] tick="
            + impact.serverTick()
            + " rawSum="
            + fmt(rawSum)
            + " substepDt="
            + fmt(subDt)
            + " contactCount="
            + impact.contactCount()
            + " J=rawSum*substepDt="
            + fmt(impact.totalImpulseJ())
            + " E_current=J^2/(2mEff)="
            + fmt(eCurrent)
            + " E_noDt=rawSum^2/(2mEff)="
            + fmt(eNoDt)
            + " kDelta="
            + (Double.isNaN(kDelta8) ? "NaN" : fmt(kDelta8))
            + " ratio_current="
            + fmtRatio(kDelta8, eCurrent)
            + " ratio_noDt="
            + fmtRatio(kDelta8, eNoDt)
            + " [target: ratio~1.0 for correct formula]";
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(auditLine).withStyle(ChatFormatting.GRAY), false);
      }

      if (impact == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI capture canonical] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         boolean velFull = impact.hasStartVelA() && impact.hasStartVelB() && impact.hasPostVelA() && impact.hasPostVelB();
         boolean velPartial = !velFull && (impact.hasPostVelA() || impact.hasPostVelB());
         ChatFormatting canonColor = velFull ? ChatFormatting.LIGHT_PURPLE : (velPartial ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY);
         String sourceTag = velFull
            ? "velocity-full"
            : (velPartial ? "velocity-partial [enable 'debug contacts on' for start vels]" : "unavailable [enable 'debug contacts on']");
         String kImpactStr = Double.isNaN(impact.kineticImpactEnergyJ()) ? "NaN" : fmt(impact.kineticImpactEnergyJ());
         String velImpStr = Double.isNaN(impact.velocityDerivedImpulseJ()) ? "NaN [all 4 vels required]" : fmt(impact.velocityDerivedImpulseJ());
         String canonLine = "[TI capture canonical] tick="
            + impact.serverTick()
            + " source="
            + sourceTag
            + " kImpact=abs(kBefore-kAfter)="
            + kImpactStr
            + " kBand="
            + KImpactBand.of(impact.kineticImpactEnergyJ())
            + " kBefore="
            + (Double.isNaN(impact.kineticBeforeJ()) ? "NaN" : fmt(impact.kineticBeforeJ()))
            + " kAfter="
            + (Double.isNaN(impact.kineticAfterJ()) ? "NaN" : fmt(impact.kineticAfterJ()))
            + " kDelta="
            + (Double.isNaN(impact.kineticDeltaMagnitudeJ()) ? "NaN" : fmt(impact.kineticDeltaMagnitudeJ()))
            + " dVRel3D="
            + (Double.isNaN(impact.deltaRelativeSpeedMagnitude()) ? "NaN" : fmt(impact.deltaRelativeSpeedMagnitude()))
            + " velImpulse=mEff*dVRel3D="
            + velImpStr
            + " exceeds="
            + b(impact.exceedsThreshold())
            + " threshold="
            + fmt(impact.materialThresholdJ());
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(canonLine).withStyle(canonColor), false);
      }

      VictimInfo victim = stats.lastVictimInfo();
      if (victim == null && impact == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI capture threshold] none").withStyle(ChatFormatting.DARK_GRAY), false);
      } else {
         VictimInfo displayVictim = victim != null ? victim : VictimInfo.unknown();
         double kImpact;
         if (displayVictim.kind() == VictimInfo.Kind.WORLD_BLOCK) {
            kImpact = stats.worldKImpactLastTick();
            if (Double.isNaN(kImpact)) {
               DeferredDamageQueue.QueueStats qsf = DeferredDamageQueue.stats();
               if (qsf.lastApplyRecord() != null) {
                  kImpact = qsf.lastApplyRecord().event().kImpact();
               } else if (qsf.lastFlushed() != null) {
                  kImpact = qsf.lastFlushed().kImpact();
               }
            }
         } else {
            kImpact = impact != null ? impact.kineticImpactEnergyJ() : (rec != null ? rec.kineticImpactEnergyJ() : Double.NaN);
         }

         double matThreshold = displayVictim.materialThresholdJ();
         boolean wouldExceed = Double.isFinite(kImpact) && kImpact > matThreshold;
         boolean noCallback = displayVictim.source() == VictimInfo.Source.NO_CALLBACK;
         ChatFormatting threshColor = wouldExceed ? ChatFormatting.RED : (noCallback ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
         String blockStr = displayVictim.blockId() != null ? displayVictim.blockId() : "none";
         String posStr = displayVictim.hasPos() ? "(" + displayVictim.posX() + "," + displayVictim.posY() + "," + displayVictim.posZ() + ")" : "unknown";
         String worldKStatusNote = "";
         if (displayVictim.kind() == VictimInfo.Kind.WORLD_BLOCK && !noCallback) {
            SableImpactCapture.WorldKImpactStatus wks = stats.worldKImpactStatusLastTick();
            if (wks == SableImpactCapture.WorldKImpactStatus.NO_START_VEL) {
               worldKStatusNote = " worldKStatus=NO_START_VEL [enable 'debug contacts on']";
            } else if (wks == SableImpactCapture.WorldKImpactStatus.NO_POST_VEL) {
               worldKStatusNote = " worldKStatus=NO_POST_VEL";
            } else if (wks == SableImpactCapture.WorldKImpactStatus.OK) {
               worldKStatusNote = " worldKStatus=OK";
            } else if (wks != SableImpactCapture.WorldKImpactStatus.NOT_SEEN) {
               worldKStatusNote = " worldKStatus=" + wks;
            }
         }

         String noteStr = noCallback ? "world contact seen; no block data (no BlockSubLevelCollisionCallback + sampling failed)" : "diagnostic-only";
         String threshLine = "[TI capture threshold] victimKind="
            + displayVictim.kind()
            + " victimBlock="
            + blockStr
            + " victimPos="
            + posStr
            + " confidence="
            + displayVictim.confidence()
            + " source="
            + displayVictim.source()
            + " materialClass="
            + displayVictim.materialClass()
            + " threshold="
            + fmt(matThreshold)
            + " kImpact="
            + (Double.isNaN(kImpact) ? "NaN" : fmt(kImpact))
            + " kBand="
            + KImpactBand.of(kImpact)
            + " wouldExceed="
            + wouldExceed
            + worldKStatusNote
            + " note="
            + noteStr;
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(threshLine).withStyle(threshColor), false);
      }

      DeferredDamageQueue.QueueStats qStats = DeferredDamageQueue.stats();
      boolean effectsEnabled = ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS;
      if (qStats.totalEnqueued() == 0L) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.literal(
                        "[TI damage queue] pending=0 totalEnqueued=0 totalFlushed=0 totalApplied=0 totalSkipped=0 effects="
                           + effectsEnabled
                           + " [no WORLD_BLOCK impacts above threshold detected yet]"
                     )
                     .withStyle(ChatFormatting.DARK_GRAY),
               false
            );
      } else {
         ChatFormatting qColor = qStats.pending() > 0 ? ChatFormatting.YELLOW : (qStats.totalApplied() > 0L ? ChatFormatting.GOLD : ChatFormatting.AQUA);
         DeferredDamageEvent lastFlushed = qStats.lastFlushed();
         String lastFlushedStr = lastFlushed == null
            ? "none"
            : "t"
               + lastFlushed.serverTick()
               + " "
               + lastFlushed.victimBlock()
               + " ("
               + lastFlushed.posX()
               + ","
               + lastFlushed.posY()
               + ","
               + lastFlushed.posZ()
               + ") kImpact="
               + fmt(lastFlushed.kImpact())
               + " class="
               + lastFlushed.materialClass()
               + " src="
               + lastFlushed.source();
         DeferredDamageQueue.ApplyRecord lastApply = qStats.lastApplyRecord();
         String lastApplyStr = lastApply == null
            ? "none"
            : lastApply.outcome()
               + " "
               + lastApply.event().victimBlock()
               + " ("
               + lastApply.event().posX()
               + ","
               + lastApply.event().posY()
               + ","
               + lastApply.event().posZ()
               + ") kImpact="
               + fmt(lastApply.event().kImpact());
         String qLine = "[TI damage queue] pending="
            + qStats.pending()
            + " totalEnqueued="
            + qStats.totalEnqueued()
            + " totalFlushed="
            + qStats.totalFlushed()
            + " totalApplied="
            + qStats.totalApplied()
            + " totalSkipped="
            + qStats.totalSkipped()
            + " effects="
            + effectsEnabled
            + " lastFlushed="
            + lastFlushedStr
            + " lastApply="
            + lastApplyStr;
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal(qLine).withStyle(qColor), false);
      }

      BlockDamageAccumulator.Snapshot lastSnap = BlockDamageAccumulator.lastUpdatedSnapshot();
      int accumEntries = BlockDamageAccumulator.entryCount();
      boolean feedbackEnabled = ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK;
      int fdbkLast = DamageFeedbackTracker.lastTickFeedbackCount();
      if (lastSnap == null) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.literal(
                        "[TI accumulator] entries=0 feedback=" + feedbackEnabled + " fdbk/tick=" + fdbkLast + " [no block impacts accumulated yet]"
                     )
                     .withStyle(ChatFormatting.DARK_GRAY),
               false
            );
      } else {
         ChatFormatting accumColor = switch (lastSnap.damageState()) {
            case INTACT -> ChatFormatting.GREEN;
            case BRUISED -> ChatFormatting.YELLOW;
            case CRACKED -> ChatFormatting.GOLD;
            case CRITICAL -> ChatFormatting.RED;
         };
         double ratioFinal = lastSnap.ratio();
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.literal(
                        "[TI accumulator] entries="
                           + accumEntries
                           + " last: level="
                           + lastSnap.key().levelKey()
                           + " block="
                           + lastSnap.key().victimBlock()
                           + " pos=("
                           + lastSnap.key().posX()
                           + ","
                           + lastSnap.key().posY()
                           + ","
                           + lastSnap.key().posZ()
                           + ") rawLast="
                           + fmt(lastSnap.lastRawImpactJ())
                           + "J effLast="
                           + fmt(lastSnap.lastEffectiveDamageJ())
                           + "J accumEff="
                           + fmt(lastSnap.accumulatedEffectiveDamageJ())
                           + "J threshold="
                           + fmt(lastSnap.thresholdJ())
                           + "J ratio="
                           + (Double.isFinite(ratioFinal) ? fmt(ratioFinal) : "NaN")
                           + " state="
                           + lastSnap.damageState()
                           + " hits="
                           + lastSnap.hitCount()
                           + " class="
                           + lastSnap.materialClass()
                           + " feedback="
                           + feedbackEnabled
                           + " fdbk/tick="
                           + fdbkLast
                     )
                     .withStyle(accumColor),
               false
            );
      }

      MaterialResponsePlanner.PlannerStats ps = MaterialResponsePlanner.stats();
      ChatFormatting plannerColor = ps.totalResponsesPlanned() > 0L ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY;
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(
            () -> Component.literal(
                     "[TI response] planned="
                        + ps.totalResponsesPlanned()
                        + " debris="
                        + ps.totalDebrisDropped()
                        + " debrisKeys="
                        + ps.debrisDroppedKeyCount()
                        + " fbe="
                        + ps.totalFutureBreakEligible()
                        + " broken="
                        + ps.totalBlocksBroken()
                        + " brokenKeys="
                        + ps.breakScheduledKeyCount()
                        + " last="
                        + ps.lastResponseType()
                  )
                  .withStyle(plannerColor),
            false
         );
      ChatFormatting crackColor = CrackOverlayTracker.activeCrackOverlays() > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY;
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(
            () -> Component.literal(
                     "[TI crack] updates="
                        + CrackOverlayTracker.totalCrackOverlayUpdates()
                        + " active="
                        + CrackOverlayTracker.activeCrackOverlays()
                        + " lastProgress="
                        + CrackOverlayTracker.lastCrackProgress()
                        + " accumulation="
                        + ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION
                  )
                  .withStyle(crackColor),
            false
         );
      return 1;
   }

   private static String b(boolean v) {
      return v ? "T" : "F";
   }

   private static String fmtRatio(double num, double den) {
      return Double.isFinite(num) && Double.isFinite(den) && den != 0.0 ? String.format(Locale.ROOT, "%.4f", num / den) : "NaN";
   }

   private static String fmt(double value) {
      return !Double.isFinite(value) ? String.valueOf(value) : String.format(Locale.ROOT, "%.3f", value);
   }

   private static int allOff(CommandContext<CommandSourceStack> ctx) {
      DiagnosticStateManager.clearAll();
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(() -> Component.literal("[TI diag] ALL diagnostics OFF. State cleared (prevPrePos, T-4 pending, snapshots)."), false);
      return 1;
   }

   private static int t4Bodies(CommandContext<CommandSourceStack> ctx) {
      return SableT4Command.listBodies((CommandSourceStack)ctx.getSource());
   }

   private static int t4Inspect(CommandContext<CommandSourceStack> ctx) {
      int id = IntegerArgumentType.getInteger(ctx, "runtimeId");
      return SableT4Command.inspectBody((CommandSourceStack)ctx.getSource(), id);
   }

   private static int t4ApplyLinear(CommandContext<CommandSourceStack> ctx) {
      int id = IntegerArgumentType.getInteger(ctx, "runtimeId");
      double fx = DoubleArgumentType.getDouble(ctx, "fx");
      double fy = DoubleArgumentType.getDouble(ctx, "fy");
      double fz = DoubleArgumentType.getDouble(ctx, "fz");
      return SableT4Command.applyLinearExperiment((CommandSourceStack)ctx.getSource(), id, fx, fy, fz);
   }

   private static int t4Apply(CommandContext<CommandSourceStack> ctx) {
      int id = IntegerArgumentType.getInteger(ctx, "runtimeId");
      double fx = DoubleArgumentType.getDouble(ctx, "fx");
      double fy = DoubleArgumentType.getDouble(ctx, "fy");
      double fz = DoubleArgumentType.getDouble(ctx, "fz");
      return SableT4Command.applyForExperiment((CommandSourceStack)ctx.getSource(), id, fx, fy, fz);
   }
}
