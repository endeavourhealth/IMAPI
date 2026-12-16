# Functional requirements

1. To be able to retrieve potential patient health query parameters from auto complete text entry by the user
2. The parameters will the record type and property, or the record type, property and concept set.

# Examples

## Example 1 - selection of type, property and set
User may enter "blood press"

Common concepts used in query are systolic arterial pressure, diastolic arterial pressure

Common concept sets include "Systolic Blood pressure", with set members that are types of systolc blood pressures

In health records there are held as concept instances in the field "concept" in the health record type "Observation"

Consequently, the user will be offered a selection of concepts to choose from along with a set of sets and when selecting sets the query clause will be generated consisting of :

{
Type: Observation
where { property: concept, is : [ {iri: Systolic Blood pressure,entails: is MemberOf} ]
}

## Example 2 - selection of type and property
User may enter "age"

Age is a very common property of the data type "patient"

User selects age and the clause is constructed
{
 type: Patient,
 property: age
}

# Initial resources

1. A set of concepts with iri and label.
2. A set of concepts sets with iri and label.
3. A relationship of "memberOf" between the concept and the sets
4. A set of health record types with iri and label.
5. A set of properties with iri and label with a data model that indicates the type of property value for that health record type
5. A binding between a concept set and the property and the type.

Each concept has a weighting which enables the commonest selections to be offered first.

# Technical requirements

To build an Open search index map to enable rapid selection of the set, property and type.

To create an open search auto complete query definition to return selections

To create second open search for fuzzy matching where auto complete fails or after initial display id the result set is low.
