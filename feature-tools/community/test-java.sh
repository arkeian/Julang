#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
task_build_dir=$(mktemp -d /tmp/w06-java.XXXXXX)
trap 'rm -rf "$task_build_dir"' EXIT
junit_jar=$(find /home/fedora/.gradle/caches/modules-2/files-2.1/junit/junit/4.13.2 -name 'junit-4.13.2.jar' -print -quit)
hamcrest_jar=$(find /home/fedora/.gradle/caches/modules-2/files-2.1/org.hamcrest/hamcrest-core -name 'hamcrest-core-*.jar' -print -quit)
gson_jar=$(find /home/fedora/.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/2.13.2 -name 'gson-2.13.2.jar' -print -quit)
javac --release 11 -cp "$junit_jar:$hamcrest_jar:$gson_jar" -d "$task_build_dir" \
 app/src/main/java/com/example/julang/rework/core/contracts/ContractIds.java \
 app/src/main/java/com/example/julang/rework/shell/ReworkTab.java \
 app/src/main/java/com/example/julang/rework/shell/ReworkDeepLink.java \
 app/src/main/java/com/example/julang/rework/community/CommunityRules.java \
 app/src/main/java/com/example/julang/rework/community/CommunityLinks.java \
 app/src/main/java/com/example/julang/rework/community/CommunityAccountGate.java \
 app/src/main/java/com/example/julang/rework/core/contracts/{AccountRef,ThreadRef,PlaceRef,DataProvenance,AppResult}.java \
 app/src/main/java/com/example/julang/rework/community/{CommunityApi,CommunityStorage,CommunityModels,CommunityRepository,CommunityPlaceLookup}.java \
 app/src/test/java/com/example/julang/rework/community/{CommunityRulesTest,CommunityRepositoryTest,CommunityPlaceJourneyTest}.java
java -cp "${task_build_dir}:$junit_jar:$hamcrest_jar:$gson_jar" org.junit.runner.JUnitCore com.example.julang.rework.community.CommunityRulesTest com.example.julang.rework.community.CommunityRepositoryTest com.example.julang.rework.community.CommunityPlaceJourneyTest
